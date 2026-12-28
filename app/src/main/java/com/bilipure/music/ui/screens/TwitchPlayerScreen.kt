package com.bilipure.music.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.http.SslError
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.bilipure.music.BuildConfig
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlaybackMode
import com.bilipure.music.core.live.LiveRepository
import com.bilipure.music.core.live.LiveRoom
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.twitch.TWITCH_BRAND_COLOR_HEX
import com.bilipure.music.core.live.twitch.TwitchAccountProfile
import com.bilipure.music.core.live.twitch.TwitchAudioPreference
import com.bilipure.music.core.live.twitch.TwitchAuthManager
import com.bilipure.music.core.live.twitch.TwitchAuthUrlValidator
import com.bilipure.music.core.live.twitch.TwitchChatMessage
import com.bilipure.music.core.live.twitch.TwitchEmbedPlayState
import com.bilipure.music.core.live.twitch.TwitchEmbedQuality
import com.bilipure.music.core.live.twitch.TwitchEmbedStartMode
import com.bilipure.music.core.live.twitch.TwitchLanguageFilter
import com.bilipure.music.core.live.twitch.TwitchPlaybackAdapter
import com.bilipure.music.core.live.twitch.TwitchPlayerDiagnostics
import com.bilipure.music.core.live.twitch.TwitchProvider
import com.bilipure.music.core.live.twitch.TwitchQualityPreference
import com.bilipure.music.core.live.twitch.TwitchRecoveryState
import com.bilipure.music.core.live.twitch.TwitchStartupTimings
import com.bilipure.music.core.live.twitch.TwitchWebViewPool
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.components.LiveRoomCard
import com.bilipure.music.ui.components.formatLivePopularity
import com.bilipure.music.ui.screens.ebook.CustomTabsHelper
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private const val TWITCH_LIVE_TAG = "MikuTwitchPlayer"
private const val MAX_CHAT_MESSAGES_IN_MEMORY = 150
private const val CHAT_BATCH_FLUSH_INTERVAL_MS = 120L

private class MikuTwitchJsBridge(
    private val onEventJson: (String) -> Unit,
) {
    @JavascriptInterface
    fun onPlayerEvent(payloadJson: String) {
        if (payloadJson.isNotBlank()) {
            onEventJson(payloadJson)
        }
    }
}

private fun sanitizeDiagUrl(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return runCatching {
        val uri = android.net.Uri.parse(raw)
        "${uri.scheme.orEmpty()}://${uri.host.orEmpty()}${uri.path.orEmpty()}"
    }.getOrDefault(raw.substringBefore('?').take(80))
}

private enum class TwitchBottomTab(val label: String) {
    CHAT("聊天"),
    PROFILE("主播资料"),
    RELATED("相关推荐"),
}

/**
 * Twitch Live Room Screen (Round-2 Performance Architecture):
 * - P0 priority: Prewarmed WebView pool (`TwitchWebViewPool`), official Interactive Embed (`OfficialEmbed`),
 *   real blurred live cover transition until first frame, zero touch interception over the video viewport.
 * - P1 priority (deferred until first frame or max 1.2s): Anonymous IRC chat & lightweight room detail refresh.
 * - P2 priority (strictly on-demand): Related rooms loaded ONLY when the Related tab is opened.
 * - P3 priority (background IO after 2.5s): Watch history write & opt-in AI translation.
 * - Full Compose recomposition isolation: chat bursts (batched every 120ms) and 2s playback stats NEVER
 *   recompose the `AndroidView` WebView host!
 * - Conservative ad/transition guard: never mistakes official Twitch ads for offline/crash or triggers reloads.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TwitchPlayerScreen(
    initialRoom: LiveRoom,
    twitchProvider: TwitchProvider,
    twitchRepository: LiveRepository,
    preferences: AppPreferences,
    twitchAuthManager: TwitchAuthManager? = null,
    onOpenInAppBrowser: (url: String, title: String) -> Unit = { _, _ -> },
    onEnterLivePlayback: () -> Unit,
    onExitLivePlayback: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val twitchPurple = Color(TWITCH_BRAND_COLOR_HEX)
    val json = remember { Json { ignoreUnknownKeys = true; isLenient = true } }

    LaunchedEffect(twitchAuthManager) {
        twitchAuthManager?.ensureLoaded()
    }
    val emptyAccountFlow = remember { MutableStateFlow<TwitchAccountProfile?>(null) }
    val emptyCanSendFlow = remember { MutableStateFlow(false) }
    val twitchAccount by (twitchAuthManager?.account ?: emptyAccountFlow).collectAsState()
    val canSendChat by (twitchAuthManager?.canSendChat ?: emptyCanSendFlow).collectAsState()

    var activeRoom by remember(initialRoom.roomId) { mutableStateOf(initialRoom) }
    val channelLogin = remember(activeRoom) {
        TwitchPlaybackAdapter.normalizeChannelLogin(activeRoom.channelLogin.ifBlank { activeRoom.roomId })
    }

    val savedQualityPrefId by preferences.twitchQualityPreference.collectAsState()
    val qualityPreference = remember(savedQualityPrefId) { TwitchQualityPreference.fromId(savedQualityPrefId) }
    val savedAudioPrefId by preferences.twitchAudioPreference.collectAsState()
    val audioPreference = remember(savedAudioPrefId) { TwitchAudioPreference.fromId(savedAudioPrefId) }
    val savedLastMuted by preferences.twitchLastMuted.collectAsState()
    // Initial muted state is captured once per channel entry so toggling mute inside the player does NOT reload the WebView!
    val initialMutedForChannel = remember(channelLogin, audioPreference) {
        audioPreference.resolveInitialMuted(savedLastMuted)
    }

    // Isolated high-frequency StateFlows so chat / stats / telemetry updates NEVER recompose the WebView!
    val detailFlow = remember(channelLogin) {
        MutableStateFlow(
            LiveRoomDetail(
                platform = LivePlatform.TWITCH,
                roomId = channelLogin,
                channelLogin = channelLogin,
                title = activeRoom.title,
                coverUrl = activeRoom.coverUrl,
                anchorUid = activeRoom.anchorUid,
                anchorName = activeRoom.anchorName.ifBlank { channelLogin },
                anchorAvatar = activeRoom.anchorAvatar,
                areaId = activeRoom.areaId,
                areaName = activeRoom.areaName,
                popularity = activeRoom.popularity,
                viewerCount = activeRoom.viewerCount,
                status = activeRoom.status,
                language = activeRoom.language,
                roomUrl = TwitchPlaybackAdapter.officialChannelUrl(channelLogin),
            )
        )
    }

    var forceWebPageFallback by remember(channelLogin) { mutableStateOf(false) }
    var startMode by remember(channelLogin) { mutableStateOf(TwitchEmbedStartMode.MUTED_AUTOPLAY) }
    var webViewRebuildKey by remember(channelLogin) { mutableIntStateOf(0) }
    val playbackMode = remember(channelLogin, forceWebPageFallback, startMode, qualityPreference, initialMutedForChannel) {
        twitchProvider.resolvePlaybackMode(
            channelLogin = channelLogin,
            webViewSupportsEmbed = !forceWebPageFallback,
            startMode = startMode,
            qualityPreference = qualityPreference,
            initialMuted = initialMutedForChannel,
        )
    }

    val diagnosticsFlow = remember(channelLogin, playbackMode, webViewRebuildKey) {
        MutableStateFlow(TwitchPlayerDiagnostics(isMuted = initialMutedForChannel))
    }
    val playbackStatsFlow = remember(channelLogin, playbackMode, webViewRebuildKey) {
        MutableStateFlow("")
    }
    val startupTimingsFlow = remember(channelLogin, playbackMode, webViewRebuildKey) {
        val now = System.currentTimeMillis()
        MutableStateFlow(TwitchStartupTimings(t0ClickMs = now, t1PageAppearMs = 0L))
    }
    val availableQualitiesFlow = remember(channelLogin) { MutableStateFlow<List<TwitchEmbedQuality>>(emptyList()) }
    val activeQualityFlow = remember(channelLogin) { MutableStateFlow("auto") }
    val firstFrameSeenFlow = remember(channelLogin, playbackMode, webViewRebuildKey) { MutableStateFlow(false) }
    val chatMessagesFlow = remember(channelLogin) { MutableStateFlow<List<TwitchChatMessage>>(emptyList()) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var isHostResumed by remember { mutableStateOf(true) }
    var webLoadError by remember(channelLogin, playbackMode, webViewRebuildKey) { mutableStateOf<String?>(null) }
    var timeoutFailureReason by remember(channelLogin, playbackMode, webViewRebuildKey) { mutableStateOf<String?>(null) }
    var autoRecoveryCount by remember(channelLogin, playbackMode, webViewRebuildKey) { mutableIntStateOf(0) }
    var v1AutoMutedStartSent by remember(channelLogin, playbackMode, webViewRebuildKey) { mutableStateOf(false) }
    var playAttemptStartedAtMs by remember(channelLogin, playbackMode, webViewRebuildKey) { mutableLongStateOf(0L) }
    var isFullscreen by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCb by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    var selectedTab by remember { mutableStateOf(TwitchBottomTab.CHAT) }
    var relatedRooms by remember(channelLogin) { mutableStateOf<List<LiveRoom>>(emptyList()) }
    var relatedRoomsLoaded by remember(channelLogin) { mutableStateOf(false) }
    var isLoadingRelated by remember(channelLogin) { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var showAiTranslateWarning by remember { mutableStateOf(false) }

    fun updateTimings(transform: (TwitchStartupTimings, Long) -> TwitchStartupTimings) {
        val cur = startupTimingsFlow.value
        val elapsed = (System.currentTimeMillis() - cur.t0ClickMs).coerceAtLeast(0L)
        val next = transform(cur, elapsed)
        if (next != cur) {
            startupTimingsFlow.value = next
        }
    }

    fun applyBridgePayload(rawJson: String) {
        if (rawJson.isBlank()) return
        runCatching {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val curDiag = diagnosticsFlow.value
            val phase = obj["phase"]?.jsonPrimitive?.contentOrNull.orEmpty().uppercase()
            val lastEv = obj["lastEvent"]?.jsonPrimitive?.contentOrNull
                ?: obj["event"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val playing = obj["playing"]?.jsonPrimitive?.booleanOrNull == true
            val ready = obj["ready"]?.jsonPrimitive?.booleanOrNull == true
            val paused = obj["paused"]?.jsonPrimitive?.booleanOrNull ?: !playing
            val blocked = obj["blocked"]?.jsonPrimitive?.booleanOrNull == true
            val offline = obj["offline"]?.jsonPrimitive?.booleanOrNull == true
            val ended = obj["ended"]?.jsonPrimitive?.booleanOrNull == true
            val muted = obj["muted"]?.jsonPrimitive?.booleanOrNull ?: curDiag.isMuted
            val err = obj["error"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val pageVer = obj["pageVersion"]?.jsonPrimitive?.intOrNull ?: 1
            val iw = obj["innerWidth"]?.jsonPrimitive?.intOrNull ?: curDiag.viewportWidthPx
            val ih = obj["innerHeight"]?.jsonPrimitive?.intOrNull ?: curDiag.viewportHeightPx
            val fw = obj["iframeWidth"]?.jsonPrimitive?.intOrNull ?: curDiag.iframeWidthPx
            val fh = obj["iframeHeight"]?.jsonPrimitive?.intOrNull ?: curDiag.iframeHeightPx
            val adActive = obj["adOrTransitionActive"]?.jsonPrimitive?.booleanOrNull ?: false
            val autoSwitches = obj["autoSwitchCount"]?.jsonPrimitive?.intOrNull ?: curDiag.autoSwitchCount
            val stutterReason = obj["stutterReason"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val recoveryWire = obj["recoveryState"]?.jsonPrimitive?.contentOrNull
            val recoveryState = if (!recoveryWire.isNullOrBlank()) TwitchRecoveryState.fromWire(recoveryWire) else curDiag.recoveryState
            val videoRes = obj["videoResolution"]?.jsonPrimitive?.contentOrNull ?: curDiag.videoResolution
            val fpsVal = obj["fps"]?.jsonPrimitive?.intOrNull ?: curDiag.fps
            val rateKbps = obj["playbackRate"]?.jsonPrimitive?.intOrNull ?: curDiag.playbackRateKbps
            val bufSec = obj["bufferSize"]?.jsonPrimitive?.doubleOrNull ?: curDiag.bufferSizeSec
            val skipped = obj["skippedFrames"]?.jsonPrimitive?.intOrNull ?: curDiag.skippedFrames
            val codecsStr = obj["codecs"]?.jsonPrimitive?.contentOrNull ?: curDiag.codecs
            val stutterCnt = obj["stutterCount"]?.jsonPrimitive?.intOrNull ?: curDiag.stutterCount
            val totalStutter = obj["totalStutterMs"]?.jsonPrimitive?.longOrNull ?: curDiag.totalStutterMs

            // Persist user-toggled mute state if changed inside official Twitch player controls
            if (lastEv == "MUTED_CHANGED" || lastEv == "API_PLAY_WITH_SOUND" || lastEv == "API_PLAY_MUTED") {
                if (preferences.twitchLastMuted.value != muted) {
                    preferences.setTwitchLastMuted(muted)
                }
            }

            // Conservative ad/transition guard: once playing, never false-alarm OFFLINE during brief ad transitions
            val nextState = when {
                err.isNotBlank() || phase == "ERROR" -> TwitchEmbedPlayState.ERROR
                ended || phase == "ENDED" -> TwitchEmbedPlayState.ENDED
                (offline || phase == "OFFLINE") && !adActive -> TwitchEmbedPlayState.OFFLINE
                playing || phase == "PLAYING" -> TwitchEmbedPlayState.PLAYING
                blocked || phase == "BLOCKED" -> TwitchEmbedPlayState.BLOCKED
                phase == "PAUSED" -> TwitchEmbedPlayState.PAUSED
                phase == "BUFFERING" -> TwitchEmbedPlayState.BUFFERING
                phase == "WAITING_USER" -> TwitchEmbedPlayState.WAITING_USER
                ready && !startMode.autoplay -> TwitchEmbedPlayState.WAITING_USER
                ready -> TwitchEmbedPlayState.READY
                else -> curDiag.state
            }

            if (ready) {
                if (curDiag.state == TwitchEmbedPlayState.INITIALIZING) timeoutFailureReason = null
                updateTimings { t, dt -> if (t.t4SdkReadyMs == null) t.copy(t4SdkReadyMs = dt) else t }
            }
            if (lastEv == "PLAY" || phase == "BUFFERING") {
                updateTimings { t, dt -> if (t.t5PlayMs == null) t.copy(t5PlayMs = dt) else t }
            }

            val statsText = obj["statsLabel"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (statsText != playbackStatsFlow.value) {
                playbackStatsFlow.value = statsText
            }

            if (nextState == TwitchEmbedPlayState.PLAYING) {
                if (!firstFrameSeenFlow.value) {
                    firstFrameSeenFlow.value = true
                }
                playAttemptStartedAtMs = 0L
                timeoutFailureReason = null
                webLoadError = null
                updateTimings { t, dt ->
                    var updated = if (t.t6PlayingMs == null) t.copy(t6PlayingMs = dt) else t
                    if (statsText.isNotBlank() && updated.t7FirstStatsMs == null) {
                        updated = updated.copy(t7FirstStatsMs = dt)
                        if (BuildConfig.DEBUG) {
                            Log.d(TWITCH_LIVE_TAG, "Startup[$channelLogin]: ${updated.formatSummary()} | $statsText")
                        }
                    }
                    updated
                }
            } else if (!firstFrameSeenFlow.value && ((ready && startMode.autoplay) ||
                    lastEv == "PLAY" || lastEv == "API_PLAY" || lastEv == "API_PLAY_MUTED")
            ) {
                if (playAttemptStartedAtMs == 0L) playAttemptStartedAtMs = System.currentTimeMillis()
            }

            val updatedDiag = TwitchPlayerDiagnostics(
                state = nextState,
                recoveryState = recoveryState,
                lastEvent = lastEv,
                isMuted = muted,
                isPaused = paused,
                viewportWidthPx = iw,
                viewportHeightPx = ih,
                iframeWidthPx = fw,
                iframeHeightPx = fh,
                workerPageVersion = pageVer,
                errorDetail = err,
                adOrTransitionActive = adActive,
                autoSwitchCount = autoSwitches,
                stutterReason = stutterReason,
                videoResolution = videoRes,
                fps = fpsVal,
                playbackRateKbps = rateKbps,
                bufferSizeSec = bufSec,
                skippedFrames = skipped,
                codecs = codecsStr,
                stutterCount = stutterCnt,
                totalStutterMs = totalStutter,
            )
            if (updatedDiag != curDiag) {
                diagnosticsFlow.value = updatedDiag
            }

            val qGroup = obj["currentQuality"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "auto" }
            if (qGroup != activeQualityFlow.value) activeQualityFlow.value = qGroup

            val qArr = obj["qualities"]?.jsonArray.orEmpty()
            val parsedQ = qArr.mapNotNull { el ->
                val qObj = el.jsonObject
                val g = qObj["group"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val n = qObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { g }
                if (g.isNotBlank()) TwitchEmbedQuality(g, n) else null
            }
            if (parsedQ.isNotEmpty() && parsedQ != availableQualitiesFlow.value) {
                availableQualitiesFlow.value = parsedQ
            }

            // Legacy v1 Worker compatibility: respect user's mute preference instead of forcing muted!
            if (pageVer == 1 && ready && !playing && !offline && !ended &&
                startMode.autoplay && !v1AutoMutedStartSent
            ) {
                v1AutoMutedStartSent = true
                playAttemptStartedAtMs = System.currentTimeMillis()
                val keepMutedJs = if (initialMutedForChannel) "true" else "false"
                webViewRef?.post {
                    runCatching {
                        webViewRef?.evaluateJavascript(
                            "if(window.mikuTwitchControl){window.mikuTwitchControl.setMuted($keepMutedJs);window.mikuTwitchControl.play();}",
                            null,
                        )
                    }
                }
            }
        }
    }

    fun triggerOfficialPlayWithSound() {
        timeoutFailureReason = null
        webLoadError = null
        playAttemptStartedAtMs = System.currentTimeMillis()
        preferences.setTwitchLastMuted(false)
        diagnosticsFlow.value = diagnosticsFlow.value.copy(
            state = TwitchEmbedPlayState.BUFFERING,
            isMuted = false,
            recoveryState = TwitchRecoveryState.RECOVERING,
        )
        webViewRef?.post {
            runCatching {
                webViewRef?.evaluateJavascript(
                    "if(window.mikuTwitchControl){if(window.mikuTwitchControl.playWithSound){window.mikuTwitchControl.playWithSound();}else{window.mikuTwitchControl.setMuted(false);window.mikuTwitchControl.play();}}",
                    null,
                )
            }
        }
    }

    fun triggerOfficialMutedPlay() {
        timeoutFailureReason = null
        webLoadError = null
        playAttemptStartedAtMs = System.currentTimeMillis()
        preferences.setTwitchLastMuted(true)
        diagnosticsFlow.value = diagnosticsFlow.value.copy(
            state = TwitchEmbedPlayState.BUFFERING,
            isMuted = true,
        )
        webViewRef?.post {
            runCatching {
                webViewRef?.evaluateJavascript(
                    "if(window.mikuTwitchControl){if(window.mikuTwitchControl.playMuted){window.mikuTwitchControl.playMuted();}else{window.mikuTwitchControl.setMuted(true);window.mikuTwitchControl.play();}}",
                    null,
                )
            }
        }
    }

    fun triggerOfficialToggleMute(targetMuted: Boolean) {
        preferences.setTwitchLastMuted(targetMuted)
        webViewRef?.post {
            runCatching {
                webViewRef?.evaluateJavascript(
                    "if(window.mikuTwitchControl){window.mikuTwitchControl.setMuted(${if (targetMuted) "true" else "false"});}",
                    null,
                )
            }
        }
        diagnosticsFlow.value = diagnosticsFlow.value.copy(isMuted = targetMuted)
    }

    fun reloadPlayerCleanly() {
        webLoadError = null
        timeoutFailureReason = null
        autoRecoveryCount = 0
        firstFrameSeenFlow.value = false
        playbackStatsFlow.value = ""
        v1AutoMutedStartSent = false
        playAttemptStartedAtMs = 0L
        startupTimingsFlow.value = TwitchStartupTimings(t0ClickMs = System.currentTimeMillis(), t1PageAppearMs = 0L)
        val desiredMuted = audioPreference.resolveInitialMuted(preferences.twitchLastMuted.value)
        diagnosticsFlow.value = TwitchPlayerDiagnostics(isMuted = desiredMuted)
        webViewRef?.reload()
    }

    val followedAnchors by twitchRepository.followedAnchors.collectAsState()
    val isFollowed = remember(followedAnchors, channelLogin) {
        followedAnchors.any { it.platform == LivePlatform.TWITCH && it.roomId.equals(channelLogin, ignoreCase = true) }
    }

    val aiTranslateEnabled by preferences.twitchChatAiTranslateEnabled.collectAsState()
    val chatClient = remember(twitchProvider) { twitchProvider.createTwitchChatClient() }
    var keywordFilterText by remember { mutableStateOf("") }

    // Sync WebView lifecycle with host Activity lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isHostResumed = true
                    runCatching {
                        webViewRef?.onResume()
                        webViewRef?.resumeTimers()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isHostResumed = false
                    runCatching { webViewRef?.onPause() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Screen-on wake lock, audio focus handoff, and safe WebView recycle (zero Activity leak!)
    DisposableEffect(Unit) {
        onEnterLivePlayback()
        if (BuildConfig.DEBUG) {
            runCatching { WebView.setWebContentsDebuggingEnabled(true) }
        }
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            chatClient.stop()
            webViewRef?.let { wv ->
                TwitchWebViewPool.recycleOrDestroy(
                    webView = wv,
                    appContext = context.applicationContext,
                    allowReuse = !rendererCrashed,
                )
            }
            webViewRef = null
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            onExitLivePlayback()
        }
    }

    // Apply landscape / portrait orientation toggle (WebView instance stays alive across switches!)
    LaunchedEffect(isFullscreen) {
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // P1 & P3 Priority Scheduler: yield network/CPU to P0 video first frame (max 1.2s wait),
    // reuse initialRoom metadata immediately, defer watch history write to background IO after 2.5s!
    LaunchedEffect(channelLogin) {
        val waitStart = System.currentTimeMillis()
        while (!firstFrameSeenFlow.value && System.currentTimeMillis() - waitStart < 1_200L) {
            delay(150L)
        }
        withContext(Dispatchers.IO) {
            twitchRepository.ensureLocalLoaded()
        }
        // Only fetch full broadcaster detail if metadata from list is incomplete (or refresh lightly for description/avatar)
        if (twitchProvider.apiService.isConfigured) {
            runCatching { twitchRepository.getRoomDetail(channelLogin) }
                .onSuccess { fresh ->
                    detailFlow.value = fresh
                    if (!fresh.status.isLive && fresh.status == LiveRoomStatus.OFFLINE && !firstFrameSeenFlow.value) {
                        diagnosticsFlow.value = diagnosticsFlow.value.copy(state = TwitchEmbedPlayState.OFFLINE)
                    }
                }
        }
        // P3: Persist watch history cleanly on IO after startup settles
        delay(1_300L)
        withContext(Dispatchers.IO) {
            runCatching { twitchRepository.recordWatchHistory(detailFlow.value) }
        }
    }

    // P1 Chat Scheduler with 120ms batched flush (prevents per-message Compose recompositions!)
    LaunchedEffect(channelLogin, twitchAccount?.userId, canSendChat) {
        chatMessagesFlow.value = emptyList()
        // Give P0 video stream a brief head start (up to 900ms or until first frame)
        val waitStart = System.currentTimeMillis()
        while (!firstFrameSeenFlow.value && System.currentTimeMillis() - waitStart < 900L) {
            delay(120L)
        }
        chatClient.aiTranslateEnabled = aiTranslateEnabled && firstFrameSeenFlow.value
        val chatCreds = if (canSendChat) {
            runCatching { twitchAuthManager?.getValidChatCredentials() }.getOrNull()
        } else {
            null
        }
        chatClient.startChannel(
            channelLogin = channelLogin,
            authLogin = chatCreds?.first,
            oauthAccessToken = chatCreds?.second,
        )

        val pendingBatch = ArrayList<TwitchChatMessage>(32)
        val batchLock = Any()

        val noticeJob = launch {
            chatClient.chatNotices.collect { notice ->
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Twitch 聊天室：$notice", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val collectorJob = launch {
            chatClient.twitchMessages.collect { incoming ->
                synchronized(batchLock) {
                    pendingBatch.add(incoming)
                }
            }
        }
        try {
            while (isActive) {
                delay(CHAT_BATCH_FLUSH_INTERVAL_MS)
                val drained: List<TwitchChatMessage> = synchronized(batchLock) {
                    if (pendingBatch.isEmpty()) emptyList()
                    else {
                        val copy = ArrayList(pendingBatch)
                        pendingBatch.clear()
                        copy
                    }
                }
                if (drained.isNotEmpty()) {
                    val merged = chatMessagesFlow.value.toMutableList()
                    for (msg in drained) {
                        val idx = merged.indexOfFirst { it.id == msg.id }
                        if (idx >= 0) merged[idx] = msg else merged.add(msg)
                    }
                    if (merged.size > MAX_CHAT_MESSAGES_IN_MEMORY) {
                        val overflow = merged.size - MAX_CHAT_MESSAGES_IN_MEMORY
                        repeat(overflow) { merged.removeAt(0) }
                    }
                    chatMessagesFlow.value = merged
                }
            }
        } finally {
            collectorJob.cancel()
            noticeJob.cancel()
        }
    }

    // P3: Activate AI translation only when user enabled it AND first frame is already playing
    LaunchedEffect(aiTranslateEnabled, channelLogin) {
        if (!aiTranslateEnabled) {
            chatClient.aiTranslateEnabled = false
        } else {
            val waitStart = System.currentTimeMillis()
            while (!firstFrameSeenFlow.value && System.currentTimeMillis() - waitStart < 5_000L) {
                delay(250L)
            }
            chatClient.aiTranslateEnabled = true
        }
    }

    // P2 On-Demand Related Rooms: NEVER fetch on room entry! Only fetch when user taps "相关推荐" tab!
    LaunchedEffect(selectedTab, channelLogin) {
        if (selectedTab != TwitchBottomTab.RELATED || relatedRoomsLoaded || isLoadingRelated) return@LaunchedEffect
        val areaId = detailFlow.value.areaId
        if (areaId.isBlank() || !twitchProvider.apiService.isConfigured) {
            relatedRoomsLoaded = true
            return@LaunchedEffect
        }
        isLoadingRelated = true
        runCatching { twitchRepository.getCategoryRooms(areaId, areaId, page = 1) }
            .onSuccess { page ->
                relatedRooms = page.rooms.filterNot { it.roomId.equals(channelLogin, ignoreCase = true) }
                relatedRoomsLoaded = true
            }
        isLoadingRelated = false
    }

    // Slow-iframe safety net (75s only if still INITIALIZING before first frame)
    LaunchedEffect(playbackMode, channelLogin, webViewRebuildKey) {
        if (playbackMode !is LivePlaybackMode.OfficialEmbed) return@LaunchedEffect
        delay(75_000L)
        if (!firstFrameSeenFlow.value &&
            diagnosticsFlow.value.state == TwitchEmbedPlayState.INITIALIZING &&
            webLoadError == null &&
            timeoutFailureReason == null
        ) {
            timeoutFailureReason = "Twitch 播放器加载较慢，可继续等待或切换到官方网页"
        }
    }

    // Secondary state sync poll + First-Frame Timeout & 1-time Auto-Recovery (pauses cleanly when backgrounded or paused!)
    LaunchedEffect(playbackMode, channelLogin, webViewRebuildKey, startMode) {
        if (playbackMode !is LivePlaybackMode.OfficialEmbed) return@LaunchedEffect
        while (isActive) {
            delay(2_000L)
            if (!isHostResumed) continue
            val curState = diagnosticsFlow.value.state
            if (curState == TwitchEmbedPlayState.PAUSED) continue

            val wv = webViewRef
            if (wv != null) {
                wv.post {
                    runCatching {
                        wv.evaluateJavascript("window.mikuTwitchControl ? window.mikuTwitchControl.getState() : ''") { raw ->
                            val decoded = decodeEmbedJson(raw)
                            if (decoded.isNotBlank()) applyBridgePayload(decoded)
                        }
                    }
                }
            }

            val st = diagnosticsFlow.value.state
            val startedAt = playAttemptStartedAtMs
            val waitingForFirstFrame = !firstFrameSeenFlow.value && startedAt > 0L &&
                st != TwitchEmbedPlayState.INITIALIZING &&
                st != TwitchEmbedPlayState.PLAYING &&
                st != TwitchEmbedPlayState.PAUSED &&
                st != TwitchEmbedPlayState.OFFLINE &&
                st != TwitchEmbedPlayState.ENDED &&
                st != TwitchEmbedPlayState.WAITING_USER
            if (waitingForFirstFrame) {
                val elapsed = System.currentTimeMillis() - startedAt
                when {
                    elapsed >= 20_000L && timeoutFailureReason == null -> {
                        val d = diagnosticsFlow.value
                        val sizeNote = if (d.iframeWidthPx > 0) {
                            "（视口 ${d.viewportWidthPx}×${d.viewportHeightPx}，播放器 ${d.iframeWidthPx}×${d.iframeHeightPx}）"
                        } else ""
                        timeoutFailureReason = when (st) {
                            TwitchEmbedPlayState.BLOCKED -> "浏览器阻止了有声自动播放，请点下方「点击播放并开启声音」或切换官方网页$sizeNote"
                            TwitchEmbedPlayState.ERROR -> d.errorDetail.ifBlank { "官方播放器脚本加载异常$sizeNote" }
                            else -> "20 秒内未收到视频首帧（状态：${st.labelZh}）$sizeNote"
                        }
                    }
                    elapsed >= 12_000L && autoRecoveryCount < 1 -> {
                        autoRecoveryCount = 1
                        diagnosticsFlow.value = diagnosticsFlow.value.copy(
                            state = TwitchEmbedPlayState.STALL,
                            recoveryState = TwitchRecoveryState.RECOVERING,
                        )
                        // Gentle recovery: NEVER overwrite user's unmuted preference!
                        if (st == TwitchEmbedPlayState.READY || st == TwitchEmbedPlayState.BUFFERING) {
                            wv?.post {
                                runCatching {
                                    wv.evaluateJavascript(
                                        "if(window.mikuTwitchControl){if(window.mikuTwitchControl.recoverPlayback){window.mikuTwitchControl.recoverPlayback();}else{window.mikuTwitchControl.play();}}",
                                        null,
                                    )
                                }
                            }
                        }
                    }
                    elapsed >= 5_000L && st == TwitchEmbedPlayState.READY -> {
                        diagnosticsFlow.value = diagnosticsFlow.value.copy(state = TwitchEmbedPlayState.BUFFERING)
                    }
                }
            }
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customFullscreenCb?.onCustomViewHidden()
                customFullscreenView = null
                customFullscreenCb = null
            }
            isFullscreen -> isFullscreen = false
            else -> onBack()
        }
    }

    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp
    val portraitPlayerHeightDp = remember(screenWidthDp, screenHeightDp) {
        val ratioHeight = screenWidthDp * 9f / 16f
        val targetMin = 300f
        val maxAllowed = (screenHeightDp * 0.48f).coerceAtLeast(240f)
        maxOf(ratioHeight, targetMin).coerceAtMost(maxAllowed).dp
    }
    val isNarrowPortrait = !isFullscreen && screenWidthDp < TwitchPlaybackAdapter.OFFICIAL_MIN_EMBED_WIDTH_DP

    val targetUrl = remember(playbackMode, channelLogin) {
        when (playbackMode) {
            is LivePlaybackMode.OfficialEmbed -> playbackMode.embedUrl
            is LivePlaybackMode.OfficialWebPage -> playbackMode.officialChannelUrl
            is LivePlaybackMode.NativeStream -> TwitchPlaybackAdapter.officialMobileChannelUrl(channelLogin)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isFullscreen) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
        ) {
            // 0. Isolated Native Top Toolbar (reads ONLY diagnosticsFlow & availableQualitiesFlow!)
            if (!isFullscreen) {
                TwitchTopControlBar(
                    playbackMode = playbackMode,
                    diagnosticsFlow = diagnosticsFlow,
                    availableQualitiesFlow = availableQualitiesFlow,
                    twitchPurple = twitchPurple,
                    onBack = onBack,
                    onToggleMute = { triggerOfficialToggleMute(it) },
                    onOpenQuality = { showQualityDialog = true },
                    onOpenDiagnostics = { showDiagnosticsDialog = true },
                    onReload = { reloadPlayerCleanly() },
                    onEnterFullscreen = { isFullscreen = true },
                )
            }

            // 1. Isolated Unobstructed Video Player Viewport (NEVER recomposes on chat or stats updates!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier.height(portraitPlayerHeightDp))
                    .background(Color(0xFF0E0E10)),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val container = FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(0xFF0E0E10.toInt())
                        }
                        val acquired = TwitchWebViewPool.acquire(ctx, startMode.autoplay)
                        val wv = acquired.webView.apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            addJavascriptInterface(
                                MikuTwitchJsBridge { payload ->
                                    post { applyBridgePayload(payload) }
                                },
                                "MikuTwitchBridge",
                            )
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view != null && callback != null) {
                                        customFullscreenView = view
                                        customFullscreenCb = callback
                                        isFullscreen = true
                                    }
                                }

                                override fun onHideCustomView() {
                                    customFullscreenView = null
                                    customFullscreenCb = null
                                    isFullscreen = false
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?,
                                ): Boolean {
                                    // Strictly allow ONLY user-initiated official Twitch HTTPS login popups (Custom Tabs)!
                                    if (!isUserGesture || resultMsg == null) return false
                                    val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                                    val popupProbe = WebView(ctx).apply {
                                        settings.javaScriptEnabled = false
                                        webViewClient = object : WebViewClient() {
                                            private fun handleTrustedPopup(url: String?): Boolean {
                                                if (TwitchAuthUrlValidator.isTrustedTwitchAuthUrl(url)) {
                                                    CustomTabsHelper.openUrl(ctx, url!!)
                                                } else if (!url.isNullOrBlank() && url != "about:blank") {
                                                    Toast.makeText(ctx, "已拦截非官方 Twitch 弹窗地址", Toast.LENGTH_SHORT).show()
                                                }
                                                post {
                                                    runCatching {
                                                        stopLoading()
                                                        destroy()
                                                    }
                                                }
                                                return true
                                            }

                                            override fun shouldOverrideUrlLoading(
                                                v: WebView?,
                                                request: WebResourceRequest?,
                                            ): Boolean = handleTrustedPopup(request?.url?.toString())
                                        }
                                    }
                                    transport.webView = popupProbe
                                    resultMsg.sendToTarget()
                                    // Safety cleanup if popup never navigates
                                    popupProbe.postDelayed({
                                        runCatching { popupProbe.destroy() }
                                    }, 8_000L)
                                    return true
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    val req = request ?: return
                                    val allowed = req.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }.toTypedArray()
                                    if (allowed.isNotEmpty()) req.grant(allowed) else req.deny()
                                }

                                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                    if (BuildConfig.DEBUG && consoleMessage != null) {
                                        val msg = consoleMessage.message().orEmpty().take(180)
                                        val src = sanitizeDiagUrl(consoleMessage.sourceId())
                                        Log.d(TWITCH_LIVE_TAG, "Console[${consoleMessage.messageLevel()}] $src: $msg")
                                    }
                                    return super.onConsoleMessage(consoleMessage)
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    updateTimings { t, dt -> if (t.t3PageLoadedMs == null) t.copy(t3PageLoadedMs = dt) else t }
                                    if (playbackMode is LivePlaybackMode.OfficialEmbed && view != null) {
                                        runCatching {
                                            view.evaluateJavascript(
                                                "(function(){var b=document.getElementById('status-banner');if(b){b.style.display='none';}})();",
                                                null,
                                            )
                                        }
                                    }
                                }

                                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                    handler?.cancel()
                                    webLoadError = "SSL 证书校验失败，已拒绝不安全连接"
                                    diagnosticsFlow.value = diagnosticsFlow.value.copy(
                                        state = TwitchEmbedPlayState.ERROR,
                                        errorDetail = webLoadError.orEmpty(),
                                    )
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?,
                                ) {
                                    if (request?.isForMainFrame == true && errorResponse != null && errorResponse.statusCode >= 400) {
                                        webLoadError = "承载页返回 HTTP ${errorResponse.statusCode}"
                                        diagnosticsFlow.value = diagnosticsFlow.value.copy(
                                            state = TwitchEmbedPlayState.ERROR,
                                            errorDetail = webLoadError.orEmpty(),
                                        )
                                    }
                                }

                                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                    if (request?.isForMainFrame == true) {
                                        webLoadError = error?.description?.toString()?.take(80) ?: "网络连接失败"
                                        diagnosticsFlow.value = diagnosticsFlow.value.copy(
                                            state = TwitchEmbedPlayState.ERROR,
                                            errorDetail = webLoadError.orEmpty(),
                                        )
                                    }
                                }

                                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                                    rendererCrashed = true
                                    webViewRef = null
                                    webLoadError = "播放器渲染进程异常，已自动重建"
                                    webViewRebuildKey++
                                    return true
                                }
                            }
                            tag = targetUrl
                            loadUrl(targetUrl)
                        }
                        updateTimings { t, dt ->
                            t.copy(t2WebViewReadyMs = dt, usedPrewarmedWebView = acquired.wasPrewarmed)
                        }
                        webViewRef = wv
                        container.addView(wv)
                        container
                    },
                    update = { container ->
                        val wv = container.getChildAt(0) as? WebView ?: return@AndroidView
                        TwitchWebViewPool.applyDynamicPlaybackSettings(wv, startMode.autoplay)
                        if (wv.tag != targetUrl) {
                            wv.tag = targetUrl
                            webLoadError = null
                            timeoutFailureReason = null
                            firstFrameSeenFlow.value = false
                            startupTimingsFlow.value = TwitchStartupTimings(
                                t0ClickMs = System.currentTimeMillis(),
                                t1PageAppearMs = 0L,
                                t2WebViewReadyMs = 0L,
                                usedPrewarmedWebView = true,
                            )
                            wv.loadUrl(targetUrl)
                        }
                    },
                )

                // Blurred real live cover transition (eliminates pure-black startup flash; disappears cleanly when playing or user tap needed!)
                if (playbackMode is LivePlaybackMode.OfficialEmbed && webLoadError == null && timeoutFailureReason == null) {
                    TwitchBlurredCoverTransition(
                        coverUrl = activeRoom.coverUrl,
                        firstFrameSeenFlow = firstFrameSeenFlow,
                        diagnosticsFlow = diagnosticsFlow,
                        twitchPurple = twitchPurple,
                    )
                }

                // In fullscreen ONLY: minimal corner exit button (never wraps fillMaxWidth or blocks center controls!)
                if (isFullscreen) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(10.dp),
                    ) {
                        PlayerOverlayIcon(Icons.Outlined.FullscreenExit, "退出全屏") { isFullscreen = false }
                    }
                }

                // Clear error or 20s timeout recovery card with 3 required actions
                val failureMsg = webLoadError ?: timeoutFailureReason
                if (!failureMsg.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.86f))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(failureMsg, fontSize = 12.sp, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { reloadPlayerCleanly() }) {
                                Text("重新加载", color = twitchPurple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            if (!forceWebPageFallback) {
                                TextButton(onClick = {
                                    startMode = if (startMode == TwitchEmbedStartMode.MUTED_AUTOPLAY) {
                                        TwitchEmbedStartMode.MANUAL_CLICK
                                    } else {
                                        TwitchEmbedStartMode.MUTED_AUTOPLAY
                                    }
                                    timeoutFailureReason = null
                                    webLoadError = null
                                }) {
                                    Text("切换兼容模式", color = Color.White, fontSize = 12.sp)
                                }
                                TextButton(onClick = {
                                    timeoutFailureReason = null
                                    webLoadError = null
                                    forceWebPageFallback = true
                                }) {
                                    Text("官方网页播放", color = Color.White, fontSize = 12.sp)
                                }
                            } else {
                                TextButton(onClick = { CustomTabsHelper.openUrl(context, detailFlow.value.roomUrl) }) {
                                    Text("Custom Tabs", color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 1.5 Isolated Non-overlapping Playback Action Bar (Play with Sound / Unmute / Ad Recovery / Narrow Portrait)
            if (!isFullscreen && playbackMode is LivePlaybackMode.OfficialEmbed) {
                TwitchPlayAssistBar(
                    diagnosticsFlow = diagnosticsFlow,
                    isNarrowPortrait = isNarrowPortrait,
                    screenWidthDp = screenWidthDp,
                    twitchPurple = twitchPurple,
                    onPlayWithSound = { triggerOfficialPlayWithSound() },
                    onUnmute = { triggerOfficialToggleMute(false) },
                    onMutedPlay = { triggerOfficialMutedPlay() },
                    onManualReconnect = { reloadPlayerCleanly() },
                    onEnterLandscape = { isFullscreen = true },
                )
            }

            // 2. Middle Anchor Metadata + Local Follow Bar + Bottom Tabs (hidden in fullscreen)
            if (!isFullscreen) {
                TwitchAnchorHeaderBar(
                    detailFlow = detailFlow,
                    isFollowed = isFollowed,
                    twitchPurple = twitchPurple,
                    onToggleFollow = { curDetail ->
                        scope.launch {
                            val nowFollowed = twitchRepository.toggleLocalFollow(curDetail)
                            Toast.makeText(
                                context,
                                if (nowFollowed) "已本地关注 ${curDetail.anchorName}" else "已取消本地关注",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onShare = { curDetail ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${curDetail.anchorName} 正在 Twitch 直播：${curDetail.title}\n${curDetail.roomUrl}")
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "分享 Twitch 直播间")) }
                    },
                )

                // 3. Bottom Tab Selector: 聊天 | 主播资料 | 相关推荐
                var chatScrollPaused by remember(channelLogin) { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgSurface)
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        TwitchBottomTab.entries.forEach { tab ->
                            val active = tab == selectedTab
                            Text(
                                text = tab.label,
                                fontSize = 13.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) twitchPurple else palette.textSecondary,
                                modifier = Modifier
                                    .clickable { selectedTab = tab }
                                    .padding(vertical = 6.dp),
                            )
                        }
                    }
                    if (selectedTab == TwitchBottomTab.CHAT) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (chatScrollPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                contentDescription = if (chatScrollPaused) "恢复滚动" else "暂停滚动",
                                tint = if (chatScrollPaused) twitchPurple else palette.textMuted,
                                modifier = Modifier.size(18.dp).clickable { chatScrollPaused = !chatScrollPaused },
                            )
                            Icon(
                                imageVector = Icons.Outlined.FilterAlt,
                                contentDescription = "关键词过滤",
                                tint = if (keywordFilterText.isNotBlank()) twitchPurple else palette.textMuted,
                                modifier = Modifier.size(18.dp).clickable { showFilterDialog = true },
                            )
                            Icon(
                                imageVector = Icons.Outlined.Translate,
                                contentDescription = "AI 实时翻译",
                                tint = if (aiTranslateEnabled) twitchPurple else palette.textMuted,
                                modifier = Modifier.size(18.dp).clickable {
                                    if (aiTranslateEnabled) {
                                        preferences.setTwitchChatAiTranslateEnabled(false)
                                        Toast.makeText(context, "已关闭 AI 弹幕翻译", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showAiTranslateWarning = true
                                    }
                                },
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

                // 4. Bottom Tab Body (Isolated sub-composables!)
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    when (selectedTab) {
                        TwitchBottomTab.CHAT -> TwitchChatPanelSection(
                            chatMessagesFlow = chatMessagesFlow,
                            chatConnStateFlow = chatClient.connectionState,
                            chatScrollPaused = chatScrollPaused,
                            aiTranslateEnabled = aiTranslateEnabled,
                            twitchPurple = twitchPurple,
                            twitchAccount = twitchAccount,
                            canSendChat = canSendChat,
                            onSendMessage = { text ->
                                val res = chatClient.sendMessage(text, twitchAccount?.displayName)
                                res.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "发送失败", Toast.LENGTH_SHORT).show()
                                }
                                res.isSuccess
                            },
                            onRequestLogin = { forceVerify ->
                                val authMgr = twitchAuthManager
                                if (authMgr == null) {
                                    Toast.makeText(context, "请先在直播首页登录 Twitch", Toast.LENGTH_SHORT).show()
                                } else {
                                    val authUrl = authMgr.buildOAuthStartUrl(forceVerify = forceVerify)
                                    CustomTabsHelper.openUrl(context, authUrl)
                                }
                            },
                        )

                        TwitchBottomTab.PROFILE -> TwitchBroadcasterProfileTab(
                            detailFlow = detailFlow,
                            twitchPurple = twitchPurple,
                            onOpenInAppBrowser = onOpenInAppBrowser,
                            onOpenCustomTabs = { url -> CustomTabsHelper.openUrl(context, url) },
                        )

                        TwitchBottomTab.RELATED -> {
                            if (isLoadingRelated) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = twitchPurple,
                                    )
                                }
                            } else if (relatedRooms.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("暂无同分区相关直播", fontSize = 13.sp, color = palette.textMuted)
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(
                                        items = relatedRooms.chunked(2),
                                        key = { pair -> pair.joinToString("_") { it.globalId } },
                                    ) { pair ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            pair.forEach { rel ->
                                                LiveRoomCard(
                                                    room = rel,
                                                    onClick = { activeRoom = rel },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen HTML5 Video Custom View overlay (matching BrowserScreen)
        val customView = customFullscreenView
        if (customView != null) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (customView.parent as? ViewGroup)?.removeView(customView)
                            addView(
                                customView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                )
            }
        }
    }

    // Quality Preference + Audio Preference + Manual Quality Dialog
    if (showQualityDialog) {
        TwitchQualityAndStatsDialog(
            currentPreference = qualityPreference,
            currentAudioPreference = audioPreference,
            availableQualitiesFlow = availableQualitiesFlow,
            activeQualityFlow = activeQualityFlow,
            playbackStatsFlow = playbackStatsFlow,
            startupTimingsFlow = startupTimingsFlow,
            diagnosticsFlow = diagnosticsFlow,
            twitchPurple = twitchPurple,
            onSelectPreference = { pref ->
                preferences.setTwitchQualityPreference(pref.id)
                val escaped = JsonPrimitive(pref.queryParam).toString()
                webViewRef?.evaluateJavascript(
                    "if(window.mikuTwitchControl){if(window.mikuTwitchControl.setQualityPreference){window.mikuTwitchControl.setQualityPreference($escaped);}else if($escaped==='auto'){window.mikuTwitchControl.setQuality('auto');}}",
                    null,
                )
            },
            onSelectAudioPreference = { audioPref ->
                preferences.setTwitchAudioPreference(audioPref.id)
                when (audioPref) {
                    TwitchAudioPreference.ALWAYS_UNMUTED -> triggerOfficialToggleMute(false)
                    TwitchAudioPreference.ALWAYS_MUTED -> triggerOfficialToggleMute(true)
                    TwitchAudioPreference.REMEMBER_LAST -> Unit
                }
            },
            onSelectManualQuality = { group ->
                preferences.setTwitchQualityPreference(if (group.equals("auto", ignoreCase = true)) "auto" else "manual")
                val escaped = JsonPrimitive(group).toString()
                webViewRef?.evaluateJavascript("window.mikuTwitchControl && window.mikuTwitchControl.setQuality($escaped)", null)
                showQualityDialog = false
            },
            onOpenFullDiagnostics = {
                showQualityDialog = false
                showDiagnosticsDialog = true
            },
            onDismiss = { showQualityDialog = false },
        )
    }

    // Dedicated "播放统计" Diagnostics Panel with sanitized clipboard export
    if (showDiagnosticsDialog) {
        TwitchDiagnosticsDialog(
            channelLogin = channelLogin,
            diagnosticsFlow = diagnosticsFlow,
            startupTimingsFlow = startupTimingsFlow,
            twitchPurple = twitchPurple,
            onCopySanitized = { report ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("MikuMiku Twitch 诊断信息", report))
                Toast.makeText(context, "已复制脱敏播放诊断信息（不含任何令牌或 Cookie）", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showDiagnosticsDialog = false },
        )
    }

    // Chat Keyword Filter Dialog
    if (showFilterDialog) {
        var input by remember { mutableStateOf(keywordFilterText) }
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            containerColor = palette.bgSurface,
            title = { Text("聊天关键词屏蔽", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("用逗号分隔要屏蔽的词") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { showFilterDialog = false }) { Text("取消", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    keywordFilterText = input.trim()
                    chatClient.blockedKeywords = input.split(',', '，').map { it.trim() }.filter { it.isNotBlank() }.toSet()
                    showFilterDialog = false
                }) { Text("应用", color = twitchPurple, fontWeight = FontWeight.Bold) }
            },
        )
    }

    // Opt-in AI Real-Time Translation Warning Dialog
    if (showAiTranslateWarning) {
        AlertDialog(
            onDismissRequest = { showAiTranslateWarning = false },
            containerColor = palette.bgSurface,
            title = { Text("开启 AI 聊天实时翻译", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Text(
                    text = "开启后，英语、日语、韩语公开聊天消息将调用你已配置的 DeepSeek / AI 接口翻译为中文。\n\n• 会产生额外网络请求与 AI Token 费用\n• 热门直播间刷屏较快时消耗可能上升\n• 随时可点击翻译图标关闭",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = palette.textSecondary,
                )
            },
            dismissButton = { TextButton(onClick = { showAiTranslateWarning = false }) { Text("保持关闭", color = palette.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    preferences.setTwitchChatAiTranslateEnabled(true)
                    showAiTranslateWarning = false
                }) { Text("确认开启", color = twitchPurple, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
private fun TwitchTopControlBar(
    playbackMode: LivePlaybackMode,
    diagnosticsFlow: StateFlow<TwitchPlayerDiagnostics>,
    availableQualitiesFlow: StateFlow<List<TwitchEmbedQuality>>,
    twitchPurple: Color,
    onBack: () -> Unit,
    onToggleMute: (Boolean) -> Unit,
    onOpenQuality: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onReload: () -> Unit,
    onEnterFullscreen: () -> Unit,
) {
    val diagnostics by diagnosticsFlow.collectAsState()
    val availableQualities by availableQualitiesFlow.collectAsState()
    val embedPlayState = diagnostics.state

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF141417))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlayerOverlayIcon(Icons.AutoMirrored.Outlined.ArrowBack, "返回", onBack)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (embedPlayState == TwitchEmbedPlayState.PLAYING) twitchPurple.copy(alpha = 0.28f)
                        else Color.White.copy(alpha = 0.12f),
                    )
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = when (playbackMode) {
                        is LivePlaybackMode.OfficialEmbed -> when {
                            diagnostics.recoveryState != TwitchRecoveryState.NORMAL -> diagnostics.recoveryState.labelZh
                            embedPlayState == TwitchEmbedPlayState.PLAYING && diagnostics.adOrTransitionActive -> "广告/切流衔接中"
                            embedPlayState == TwitchEmbedPlayState.PLAYING && diagnostics.isMuted -> "静音播放中"
                            else -> embedPlayState.labelZh
                        }
                        is LivePlaybackMode.OfficialWebPage -> "官方网页模式"
                        is LivePlaybackMode.NativeStream -> "原生流"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (playbackMode is LivePlaybackMode.OfficialEmbed) {
                PlayerOverlayIcon(
                    icon = if (diagnostics.isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    desc = if (diagnostics.isMuted) "开启声音" else "静音",
                ) { onToggleMute(!diagnostics.isMuted) }
                PlayerOverlayIcon(Icons.Outlined.HighQuality, "画质与声音设置", onOpenQuality)
                PlayerOverlayIcon(Icons.Outlined.Info, "播放统计", onOpenDiagnostics)
            }
            PlayerOverlayIcon(Icons.Outlined.Refresh, "重新加载", onReload)
            PlayerOverlayIcon(Icons.Outlined.Fullscreen, "全屏切换", onEnterFullscreen)
        }
    }
}

@Composable
private fun TwitchBlurredCoverTransition(
    coverUrl: String,
    firstFrameSeenFlow: StateFlow<Boolean>,
    diagnosticsFlow: StateFlow<TwitchPlayerDiagnostics>,
    twitchPurple: Color,
) {
    val firstFrameSeen by firstFrameSeenFlow.collectAsState()
    val diagnostics by diagnosticsFlow.collectAsState()
    // Only show blurred cover while loading/buffering before first frame; hide immediately once user tap is required or playing!
    val showCover = !firstFrameSeen && (
        diagnostics.state == TwitchEmbedPlayState.INITIALIZING ||
            diagnostics.state == TwitchEmbedPlayState.READY ||
            diagnostics.state == TwitchEmbedPlayState.BUFFERING
        )

    AnimatedVisibility(
        visible = showCover,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(260)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0E10)),
            contentAlignment = Alignment.Center,
        ) {
            if (coverUrl.isNotBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(12.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.50f)),
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = twitchPurple,
                )
                Text(
                    text = when (diagnostics.state) {
                        TwitchEmbedPlayState.READY, TwitchEmbedPlayState.BUFFERING -> "正在缓冲首帧画面…"
                        else -> "正在连接官方播放器…"
                    },
                    fontSize = 12.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun TwitchPlayAssistBar(
    diagnosticsFlow: StateFlow<TwitchPlayerDiagnostics>,
    isNarrowPortrait: Boolean,
    screenWidthDp: Int,
    twitchPurple: Color,
    onPlayWithSound: () -> Unit,
    onUnmute: () -> Unit,
    onMutedPlay: () -> Unit,
    onManualReconnect: () -> Unit,
    onEnterLandscape: () -> Unit,
) {
    val diagnostics by diagnosticsFlow.collectAsState()
    val state = diagnostics.state
    val recovery = diagnostics.recoveryState
    val showRecoveryFailed = recovery == TwitchRecoveryState.RECOVERY_FAILED
    val showUnmuteBar = state == TwitchEmbedPlayState.PLAYING && diagnostics.isMuted && !showRecoveryFailed
    val showPlayBlockedBar = (state == TwitchEmbedPlayState.BLOCKED || state == TwitchEmbedPlayState.WAITING_USER) && !showRecoveryFailed
    val showStallBar = state == TwitchEmbedPlayState.STALL && !showRecoveryFailed
    if (!showRecoveryFailed && !showUnmuteBar && !showPlayBlockedBar && !showStallBar && !isNarrowPortrait) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1F))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = when {
                showRecoveryFailed -> "广告切换或缓冲后未能自动恢复，请手动重连"
                showPlayBlockedBar -> "浏览器限制了有声自动播放，点击右侧按钮立即有声播放"
                showUnmuteBar -> "当前处于静音状态，点击可开启声音并记住偏好"
                showStallBar -> "画面短暂停滞，可继续等待或点击恢复播放"
                else -> "当前竖屏宽度 ${screenWidthDp}dp，横屏可获得更佳官方嵌入体验"
            },
            fontSize = 11.2.sp,
            color = Color(0xFFDADAE0),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                showRecoveryFailed -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(twitchPurple)
                            .clickable(onClick = onManualReconnect)
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    ) {
                        Text("重新连接", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                showPlayBlockedBar -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(twitchPurple)
                            .clickable(onClick = onPlayWithSound)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("点击播放并开启声音", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onMutedPlay)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text("静音", fontSize = 11.sp, color = Color.White)
                    }
                }
                showUnmuteBar -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(twitchPurple)
                            .clickable(onClick = onUnmute)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("开启声音", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                showStallBar -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(twitchPurple)
                            .clickable(onClick = onPlayWithSound)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("恢复播放", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
            if (isNarrowPortrait) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onEnterLandscape)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text("横屏", fontSize = 11.sp, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun TwitchAnchorHeaderBar(
    detailFlow: StateFlow<LiveRoomDetail>,
    isFollowed: Boolean,
    twitchPurple: Color,
    onToggleFollow: (LiveRoomDetail) -> Unit,
    onShare: (LiveRoomDetail) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val detail by detailFlow.collectAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bgSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(twitchPurple.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            if (detail.anchorAvatar.isNotBlank()) {
                AsyncImage(
                    model = detail.anchorAvatar,
                    contentDescription = detail.anchorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
            } else {
                Text(detail.anchorName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = twitchPurple)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = detail.title.ifBlank { detail.anchorName },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val metaLine = buildList {
                add(detail.anchorName)
                if (detail.areaName.isNotBlank()) add(detail.areaName)
                detail.viewerCount?.takeIf { it > 0L }?.let { add("${formatLivePopularity(it)}人观看") }
                TwitchLanguageFilter.displayBadge(detail.language).takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            Text(metaLine, fontSize = 11.5.sp, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (isFollowed) palette.bgElevated else twitchPurple)
                .clickable { onToggleFollow(detail) }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (isFollowed) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = null,
                tint = if (isFollowed) twitchPurple else Color.White,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = if (isFollowed) "已关注" else "关注",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isFollowed) palette.textPrimary else Color.White,
            )
        }

        Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = "分享直播间",
            tint = palette.textSecondary,
            modifier = Modifier.size(20.dp).clickable { onShare(detail) },
        )
    }
}

@Composable
private fun TwitchChatPanelSection(
    chatMessagesFlow: StateFlow<List<TwitchChatMessage>>,
    chatConnStateFlow: StateFlow<LiveDanmakuConnectionState>,
    chatScrollPaused: Boolean,
    aiTranslateEnabled: Boolean,
    twitchPurple: Color,
    twitchAccount: TwitchAccountProfile?,
    canSendChat: Boolean,
    onSendMessage: (String) -> Boolean,
    onRequestLogin: (forceVerify: Boolean) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val chatMessages by chatMessagesFlow.collectAsState()
    val chatConnState by chatConnStateFlow.collectAsState()
    val chatListState = rememberLazyListState()
    var draftMessage by remember { mutableStateOf("") }

    LaunchedEffect(chatMessages.size, chatScrollPaused) {
        if (!chatScrollPaused && chatMessages.isNotEmpty()) {
            runCatching { chatListState.scrollToItem(chatMessages.lastIndex) }
        }
    }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (twitchAccount != null && canSendChat) {
                    "聊天室（@${twitchAccount.displayName}）· ${chatConnState.labelZh}"
                } else {
                    "聊天室 · ${chatConnState.labelZh}"
                },
                fontSize = 11.sp,
                color = palette.textMuted,
            )
            if (aiTranslateEnabled) {
                Text("AI 翻译已开启", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = twitchPurple)
            }
        }
        LazyColumn(
            state = chatListState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(chatMessages, key = { it.id }) { msg ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = msg.userName,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(msg.colorRgb),
                            maxLines = 1,
                        )
                        Text(
                            text = msg.text,
                            fontSize = 12.8.sp,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (msg.translatedText.isNotBlank()) {
                        Text(
                            text = "译：${msg.translatedText}",
                            fontSize = 11.5.sp,
                            color = twitchPurple,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
        if (twitchAccount != null && canSendChat) {
            val submit = {
                val text = draftMessage.trim()
                if (text.isNotEmpty() && onSendMessage(text)) {
                    draftMessage = ""
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.bgElevated)
                        .border(0.8.dp, palette.divider, RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draftMessage.isEmpty()) {
                        Text(
                            text = "发送聊天消息...",
                            fontSize = 13.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = draftMessage,
                        onValueChange = { if (it.length <= 500) draftMessage = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.sp, color = palette.textPrimary),
                        cursorBrush = SolidColor(twitchPurple),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val canSubmit = draftMessage.isNotBlank() && chatConnState == LiveDanmakuConnectionState.CONNECTED
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (canSubmit) twitchPurple else twitchPurple.copy(alpha = 0.35f))
                        .clickable(enabled = canSubmit) { submit() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "发送",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        } else if (twitchAccount != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "补充聊天权限后即可发言",
                    fontSize = 12.sp,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(twitchPurple)
                        .clickable { onRequestLogin(true) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "重新授权",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "登录后即可发送聊天消息",
                    fontSize = 12.sp,
                    color = palette.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(twitchPurple)
                        .clickable { onRequestLogin(false) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "登录 Twitch",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun TwitchBroadcasterProfileTab(
    detailFlow: StateFlow<LiveRoomDetail>,
    twitchPurple: Color,
    onOpenInAppBrowser: (String, String) -> Unit,
    onOpenCustomTabs: (String) -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val detail by detailFlow.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("主播简介", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Text(
            text = detail.description.ifBlank { "主播暂未填写公开简介。" },
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = palette.textSecondary,
        )
        Text("频道 ID：${detail.channelLogin}", fontSize = 12.5.sp, color = palette.textMuted)
        Text("当前分类：${detail.areaName.ifBlank { "未分类" }}", fontSize = 12.5.sp, color = palette.textMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { onOpenInAppBrowser(detail.roomUrl, detail.anchorName) }) {
                Icon(Icons.Outlined.Language, contentDescription = null, tint = twitchPurple, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("在内置浏览器打开", color = twitchPurple)
            }
            TextButton(onClick = { onOpenCustomTabs(detail.roomUrl) }) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("Custom Tabs 兜底", color = palette.textSecondary)
            }
        }
    }
}

@Composable
private fun TwitchQualityAndStatsDialog(
    currentPreference: TwitchQualityPreference,
    currentAudioPreference: TwitchAudioPreference,
    availableQualitiesFlow: StateFlow<List<TwitchEmbedQuality>>,
    activeQualityFlow: StateFlow<String>,
    playbackStatsFlow: StateFlow<String>,
    startupTimingsFlow: StateFlow<TwitchStartupTimings>,
    diagnosticsFlow: StateFlow<TwitchPlayerDiagnostics>,
    twitchPurple: Color,
    onSelectPreference: (TwitchQualityPreference) -> Unit,
    onSelectAudioPreference: (TwitchAudioPreference) -> Unit,
    onSelectManualQuality: (String) -> Unit,
    onOpenFullDiagnostics: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val availableQualities by availableQualitiesFlow.collectAsState()
    val activeQuality by activeQualityFlow.collectAsState()
    val playbackStats by playbackStatsFlow.collectAsState()
    val startupTimings by startupTimingsFlow.collectAsState()
    val diagnostics by diagnosticsFlow.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        title = { Text("画质与播放声音设置", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Brief live status summary + link to full diagnostics panel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgElevated)
                        .clickable(onClick = onOpenFullDiagnostics)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (playbackStats.isNotBlank()) {
                        Text(playbackStats, fontSize = 11.8.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
                    }
                    Text(
                        text = "起播监测：${startupTimings.formatSummary()} · 点击查看完整播放统计",
                        fontSize = 11.sp,
                        color = twitchPurple,
                    )
                }

                // Audio Startup Preference
                Text("进入直播间声音偏好", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                TwitchAudioPreference.entries.forEach { audioPref ->
                    val selected = currentAudioPreference == audioPref
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) twitchPurple.copy(alpha = 0.14f) else palette.bgElevated)
                            .border(
                                width = if (selected) 0.9.dp else 0.dp,
                                color = if (selected) twitchPurple.copy(alpha = 0.5f) else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectAudioPreference(audioPref) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = audioPref.labelZh,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) twitchPurple else palette.textPrimary,
                        )
                    }
                }

                // 5-tier Quality Preference
                Text("清晰度自适应策略", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                listOf(
                    TwitchQualityPreference.AUTO,
                    TwitchQualityPreference.SMOOTH_FIRST,
                    TwitchQualityPreference.BALANCED,
                    TwitchQualityPreference.HD_FIRST,
                ).forEach { pref ->
                    val selected = currentPreference == pref
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) twitchPurple.copy(alpha = 0.14f) else palette.bgElevated)
                            .border(
                                width = if (selected) 0.9.dp else 0.dp,
                                color = if (selected) twitchPurple.copy(alpha = 0.5f) else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectPreference(pref) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = pref.labelZh,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) twitchPurple else palette.textPrimary,
                        )
                    }
                }

                if (availableQualities.isNotEmpty()) {
                    Text("手动选择官方清晰度（选择后不自动覆盖）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                    availableQualities.forEach { q ->
                        val active = q.group.equals(activeQuality, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) twitchPurple.copy(alpha = 0.14f) else palette.bgElevated)
                                .clickable { onSelectManualQuality(q.group) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = q.name,
                                fontSize = 12.8.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) twitchPurple else palette.textPrimary,
                            )
                        }
                    }
                }

                Text(
                    text = "注：Twitch 官方嵌入播放器内部自动管理低延迟与 CDN 线路，未向第三方开放手动节点/延迟开关，因此本页仅提供官方真实支持的清晰度与声音控制。",
                    fontSize = 11.sp,
                    color = palette.textMuted,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = palette.textSecondary) } },
    )
}

@Composable
private fun TwitchDiagnosticsDialog(
    channelLogin: String,
    diagnosticsFlow: StateFlow<TwitchPlayerDiagnostics>,
    startupTimingsFlow: StateFlow<TwitchStartupTimings>,
    twitchPurple: Color,
    onCopySanitized: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalBiliPurePalette.current
    val diagnostics by diagnosticsFlow.collectAsState()
    val startupTimings by startupTimingsFlow.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface,
        title = { Text("播放统计 · $channelLogin", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DiagMetricRow("当前分辨率", diagnostics.videoResolution.ifBlank { "等待采集" })
                DiagMetricRow("当前帧率", if (diagnostics.fps >= 0) "${diagnostics.fps} FPS" else "等待采集")
                DiagMetricRow("视频码率", if (diagnostics.playbackRateKbps >= 0) "${diagnostics.playbackRateKbps} kbps" else "等待采集")
                DiagMetricRow(
                    "缓冲时长",
                    if (diagnostics.bufferSizeSec >= 0.0) String.format(java.util.Locale.US, "%.1f 秒", diagnostics.bufferSizeSec) else "等待采集",
                )
                DiagMetricRow("累计掉帧", if (diagnostics.skippedFrames >= 0) "${diagnostics.skippedFrames}" else "等待采集")
                DiagMetricRow("首帧耗时 (T6)", startupTimings.t6PlayingMs?.let { "${it} ms" } ?: "未完成")
                DiagMetricRow("起播阶段详情", startupTimings.formatSummary())
                DiagMetricRow("卡顿次数", "${diagnostics.stutterCount} 次")
                DiagMetricRow("累计卡顿时间", "${diagnostics.totalStutterMs} ms")
                DiagMetricRow("播放与恢复状态", "${diagnostics.state.labelZh} / ${diagnostics.recoveryState.labelZh}")
                DiagMetricRow("声音与保护", "${if (diagnostics.isMuted) "静音" else "有声"} · 广告保护=${if (diagnostics.adOrTransitionActive) "开" else "关"}")
                DiagMetricRow("Worker 播放器", "v${diagnostics.workerPageVersion}（自动切档 ${diagnostics.autoSwitchCount} 次）")
                if (diagnostics.codecs.isNotBlank()) {
                    DiagMetricRow("解码格式", diagnostics.codecs)
                }
                if (diagnostics.stutterReason.isNotBlank()) {
                    DiagMetricRow("最近状态说明", diagnostics.stutterReason)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onCopySanitized(diagnostics.buildSanitizedReport(channelLogin, startupTimings)) }) {
                Text("复制脱敏诊断信息", color = twitchPurple, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = palette.textSecondary) }
        },
    )
}

@Composable
private fun DiagMetricRow(label: String, value: String) {
    val palette = LocalBiliPurePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.bgElevated)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 11.8.sp, color = palette.textSecondary)
        Text(value, fontSize = 11.8.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
    }
}

@Composable
private fun PlayerOverlayIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

private fun decodeEmbedJson(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return ""
    val unquoted = if (raw.length >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) {
        raw.substring(1, raw.length - 1)
    } else raw
    return unquoted.replace("\\\"", "\"").replace("\\\\", "\\")
}
