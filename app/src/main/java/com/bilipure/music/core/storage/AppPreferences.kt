package com.bilipure.music.core.storage

import android.content.Context
import android.content.SharedPreferences
import com.bilipure.music.core.update.UpdatePackageVariant
import com.bilipure.music.core.update.UpdateRouteKind
import com.bilipure.music.core.update.UpdateSourcePreference
import com.bilipure.music.domain.model.ArticleFeedbackProfile
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.DanmakuConfig
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.EqPreset
import com.bilipure.music.domain.model.PlayMode
import com.bilipure.music.domain.model.PlayerStyle
import com.bilipure.music.domain.model.RoamMode
import com.bilipure.music.domain.model.VideoAspectMode
import com.bilipure.music.domain.model.VideoAiThinkingDepth
import com.bilipure.music.ui.theme.AppLanguage
import com.bilipure.music.ui.theme.AppThemeId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("bilipure_settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _themeId = MutableStateFlow(loadInitialTheme())
    val themeId: StateFlow<AppThemeId> = _themeId.asStateFlow()

    private val _language = MutableStateFlow(
        AppLanguage.fromId(prefs.getString(KEY_LANGUAGE, AppLanguage.ZH.id))
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private fun loadInitialTheme(): AppThemeId = AppThemeId.fromId(prefs.getString(KEY_THEME, null))

    private fun loadInitialPlayerStyle(): PlayerStyle {
        if (!prefs.getBoolean(KEY_MIGRATED_PLAYER_STYLE_PW_V1, false)) {
            prefs.edit()
                .putBoolean(KEY_MIGRATED_PLAYER_STYLE_PW_V1, true)
                .putString(KEY_PLAYER_STYLE, PlayerStyle.PURE_WHITE_CARD.id)
                .apply()
            return PlayerStyle.PURE_WHITE_CARD
        }
        return PlayerStyle.fromId(prefs.getString(KEY_PLAYER_STYLE, PlayerStyle.PURE_WHITE_CARD.id))
    }

    private val _sakuraEnabled = MutableStateFlow(prefs.getBoolean("player_sakura_enabled", true))
    val sakuraEnabled: StateFlow<Boolean> = _sakuraEnabled.asStateFlow()

    fun setSakuraEnabled(enabled: Boolean) {
        _sakuraEnabled.value = enabled
        prefs.edit().putBoolean("player_sakura_enabled", enabled).apply()
    }

    private val _playerStyle = MutableStateFlow(loadInitialPlayerStyle())
    val playerStyle: StateFlow<PlayerStyle> = _playerStyle.asStateFlow()

    private fun loadInitialAudioQuality(): AudioQuality {
        val raw = prefs.getString(KEY_QUALITY, null)
        if (!prefs.getBoolean(KEY_QUALITY_DEFAULT_192K_MIGRATED, false)) {
            val migrated = if (raw.isNullOrBlank() || raw == AudioQuality.AUTO.id) {
                AudioQuality.HIGH_192K
            } else {
                AudioQuality.fromId(raw)
            }
            prefs.edit()
                .putString(KEY_QUALITY, migrated.id)
                .putBoolean(KEY_QUALITY_DEFAULT_192K_MIGRATED, true)
                .apply()
            return migrated
        }
        return AudioQuality.fromId(raw ?: AudioQuality.HIGH_192K.id)
    }

    private val _audioQuality = MutableStateFlow(loadInitialAudioQuality())
    val audioQuality: StateFlow<AudioQuality> = _audioQuality.asStateFlow()

    private val _cleanTitleEnabled = MutableStateFlow(prefs.getBoolean(KEY_CLEAN_TITLE, true))
    val cleanTitleEnabled: StateFlow<Boolean> = _cleanTitleEnabled.asStateFlow()

    private val _showLyricTranslation = MutableStateFlow(prefs.getBoolean(KEY_LYRIC_TRANSLATION, true))
    val showLyricTranslation: StateFlow<Boolean> = _showLyricTranslation.asStateFlow()

    private val _autoPlayNext = MutableStateFlow(prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true))
    val autoPlayNext: StateFlow<Boolean> = _autoPlayNext.asStateFlow()

    private val _volumeHapticEnabled = MutableStateFlow(prefs.getBoolean(KEY_VOLUME_HAPTIC, true))
    val volumeHapticEnabled: StateFlow<Boolean> = _volumeHapticEnabled.asStateFlow()

    private val _seekHapticEnabled = MutableStateFlow(prefs.getBoolean(KEY_SEEK_HAPTIC, true))
    val seekHapticEnabled: StateFlow<Boolean> = _seekHapticEnabled.asStateFlow()

    private val _autoAiLyrics = MutableStateFlow(prefs.getBoolean(KEY_AUTO_AI_LYRICS, true))
    val autoAiLyrics: StateFlow<Boolean> = _autoAiLyrics.asStateFlow()

    private val _ambientBgEnabled = MutableStateFlow(prefs.getBoolean(KEY_AMBIENT_BG, true))
    val ambientBgEnabled: StateFlow<Boolean> = _ambientBgEnabled.asStateFlow()

    private val _glassEffectEnabled = MutableStateFlow(prefs.getBoolean(KEY_GLASS_EFFECT, true))
    val glassEffectEnabled: StateFlow<Boolean> = _glassEffectEnabled.asStateFlow()

    private val _reducedMotionEnabled = MutableStateFlow(prefs.getBoolean(KEY_REDUCED_MOTION, false))
    val reducedMotionEnabled: StateFlow<Boolean> = _reducedMotionEnabled.asStateFlow()

    private val _showFollowedLiveCapsules = MutableStateFlow(prefs.getBoolean(KEY_SHOW_FOLLOWED_LIVE_CAPSULES, true))
    val showFollowedLiveCapsules: StateFlow<Boolean> = _showFollowedLiveCapsules.asStateFlow()

    fun setShowFollowedLiveCapsules(enabled: Boolean) {
        _showFollowedLiveCapsules.value = enabled
        prefs.edit().putBoolean(KEY_SHOW_FOLLOWED_LIVE_CAPSULES, enabled).apply()
    }

    // First-launch 5-card Stitch Feature Onboarding flag
    private val _hasSeenFeatureOnboarding = MutableStateFlow(prefs.getBoolean(KEY_HAS_SEEN_FEATURE_ONBOARDING, false))
    val hasSeenFeatureOnboarding: StateFlow<Boolean> = _hasSeenFeatureOnboarding.asStateFlow()

    fun setHasSeenFeatureOnboarding(seen: Boolean) {
        _hasSeenFeatureOnboarding.value = seen
        prefs.edit().putBoolean(KEY_HAS_SEEN_FEATURE_ONBOARDING, seen).apply()
    }

    // 2nd-Floor Video Zone Sunny Day Mode (白蓝色) vs Dark Mode (黑粉色)
    private val _videoSunnyMode = MutableStateFlow(prefs.getBoolean(KEY_VIDEO_SUNNY_MODE, false))
    val videoSunnyMode: StateFlow<Boolean> = _videoSunnyMode.asStateFlow()

    fun setVideoSunnyMode(enabled: Boolean) {
        _videoSunnyMode.value = enabled
        prefs.edit().putBoolean(KEY_VIDEO_SUNNY_MODE, enabled).apply()
    }

    fun toggleVideoSunnyMode() {
        setVideoSunnyMode(!_videoSunnyMode.value)
    }

    // AI In-Video Ad / Sponsor Detection & Skipping
    private val _aiAdSkipEnabled = MutableStateFlow(prefs.getBoolean(KEY_AI_AD_SKIP_ENABLED, true))
    val aiAdSkipEnabled: StateFlow<Boolean> = _aiAdSkipEnabled.asStateFlow()

    fun setAiAdSkipEnabled(enabled: Boolean) {
        _aiAdSkipEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AI_AD_SKIP_ENABLED, enabled).apply()
    }

    private val _aiAdAutoSkip = MutableStateFlow(prefs.getBoolean(KEY_AI_AD_AUTO_SKIP, false))
    val aiAdAutoSkip: StateFlow<Boolean> = _aiAdAutoSkip.asStateFlow()

    fun setAiAdAutoSkip(enabled: Boolean) {
        _aiAdAutoSkip.value = enabled
        prefs.edit().putBoolean(KEY_AI_AD_AUTO_SKIP, enabled).apply()
    }

    private val _pinnedLiveCapsuleKeys = MutableStateFlow(
        prefs.getStringSet(KEY_PINNED_LIVE_CAPSULES, emptySet())?.toSet() ?: emptySet(),
    )
    val pinnedLiveCapsuleKeys: StateFlow<Set<String>> = _pinnedLiveCapsuleKeys.asStateFlow()

    fun togglePinnedLiveCapsule(dedupKey: String) {
        if (dedupKey.isBlank()) return
        val next = _pinnedLiveCapsuleKeys.value.toMutableSet()
        if (!next.add(dedupKey)) next.remove(dedupKey)
        _pinnedLiveCapsuleKeys.value = next.toSet()
        prefs.edit().putStringSet(KEY_PINNED_LIVE_CAPSULES, next).apply()
    }

    private fun loadDrawerQuickActionIds(): List<String>? {
        if (!prefs.contains(KEY_DRAWER_QUICK_ACTIONS)) return null
        val raw = prefs.getString(KEY_DRAWER_QUICK_ACTIONS, null) ?: return null
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
    }

    private val _drawerQuickActionIds = MutableStateFlow<List<String>?>(loadDrawerQuickActionIds())
    val drawerQuickActionIds: StateFlow<List<String>?> = _drawerQuickActionIds.asStateFlow()

    fun setDrawerQuickActionIds(ids: List<String>) {
        val clean = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        _drawerQuickActionIds.value = clean
        prefs.edit().putString(KEY_DRAWER_QUICK_ACTIONS, json.encodeToString(clean)).apply()
    }

    fun resetDrawerQuickActionIds() {
        _drawerQuickActionIds.value = null
        prefs.edit().remove(KEY_DRAWER_QUICK_ACTIONS).apply()
    }

    private val _splashDurationMs = MutableStateFlow(
        run {
            if (!prefs.getBoolean(KEY_MIGRATED_SPLASH_2200_V1, false)) {
                prefs.edit()
                    .putInt(KEY_SPLASH_DURATION_MS, DEFAULT_SPLASH_DURATION_MS)
                    .putBoolean(KEY_MIGRATED_SPLASH_2200_V1, true)
                    .apply()
                DEFAULT_SPLASH_DURATION_MS
            } else {
                prefs.getInt(KEY_SPLASH_DURATION_MS, DEFAULT_SPLASH_DURATION_MS).coerceIn(800, 4000)
            }
        }
    )
    val splashDurationMs: StateFlow<Int> = _splashDurationMs.asStateFlow()

    private val _splashCustomImagePath = MutableStateFlow(prefs.getString(KEY_SPLASH_IMAGE_PATH, "").orEmpty())
    val splashCustomImagePath: StateFlow<String> = _splashCustomImagePath.asStateFlow()

    private val _splashCustomSlogan = MutableStateFlow(prefs.getString(KEY_SPLASH_SLOGAN, "").orEmpty())
    val splashCustomSlogan: StateFlow<String> = _splashCustomSlogan.asStateFlow()

    private val _splashShowLogo = MutableStateFlow(prefs.getBoolean(KEY_SPLASH_SHOW_LOGO, true))
    val splashShowLogo: StateFlow<Boolean> = _splashShowLogo.asStateFlow()

    private val _splashShowSlogan = MutableStateFlow(prefs.getBoolean(KEY_SPLASH_SHOW_SLOGAN, true))
    val splashShowSlogan: StateFlow<Boolean> = _splashShowSlogan.asStateFlow()

    private val _splashHapticEnabled = MutableStateFlow(prefs.getBoolean(KEY_SPLASH_HAPTIC, true))
    val splashHapticEnabled: StateFlow<Boolean> = _splashHapticEnabled.asStateFlow()

    private val _splashBuiltInMode = MutableStateFlow(
        prefs.getString(KEY_SPLASH_BUILTIN_MODE, DEFAULT_SPLASH_BUILTIN_MODE).orEmpty()
            .ifBlank { DEFAULT_SPLASH_BUILTIN_MODE }
    )
    val splashBuiltInMode: StateFlow<String> = _splashBuiltInMode.asStateFlow()

    private val _splashRotationIndex = MutableStateFlow(prefs.getInt(KEY_SPLASH_ROTATION_INDEX, 0).coerceAtLeast(0))
    val splashRotationIndex: StateFlow<Int> = _splashRotationIndex.asStateFlow()

    private val _playMode = MutableStateFlow(
        PlayMode.entries.getOrElse(prefs.getInt(KEY_PLAY_MODE, 0)) { PlayMode.SEQUENCE }
    )
    val playMode: StateFlow<PlayMode> = _playMode.asStateFlow()

    private val _roamMode = MutableStateFlow(
        RoamMode.fromId(prefs.getString(KEY_ROAM_MODE, RoamMode.BALANCED.id))
    )
    val roamMode: StateFlow<RoamMode> = _roamMode.asStateFlow()

    private val _eqEnabled = MutableStateFlow(prefs.getBoolean(KEY_EQ_ENABLED, false))
    val eqEnabled: StateFlow<Boolean> = _eqEnabled.asStateFlow()

    private val _eqPreset = MutableStateFlow(
        EqPreset.fromId(prefs.getString(KEY_EQ_PRESET, EqPreset.FLAT.id))
    )
    val eqPreset: StateFlow<EqPreset> = _eqPreset.asStateFlow()

    private val _loudnessNormalizationEnabled = MutableStateFlow(prefs.getBoolean(KEY_LOUDNESS_NORM_ENABLED, false))
    val loudnessNormalizationEnabled: StateFlow<Boolean> = _loudnessNormalizationEnabled.asStateFlow()

    // Optional fade/crossfade transition seconds: 0 (off), 1, 2, 3, 5, 8
    private val _crossfadeSeconds = MutableStateFlow(prefs.getInt(KEY_CROSSFADE_SECONDS, 0).coerceIn(0, 8))
    val crossfadeSeconds: StateFlow<Int> = _crossfadeSeconds.asStateFlow()

    // Auto-cache quota in MB (default 500 MB; 0 = disabled; stops caching new songs once reached)
    private val _streamCacheLimitMb = MutableStateFlow(
        prefs.getInt(KEY_STREAM_CACHE_LIMIT_MB, DEFAULT_STREAM_CACHE_LIMIT_MB).coerceIn(0, 20480)
    )
    val streamCacheLimitMb: StateFlow<Int> = _streamCacheLimitMb.asStateFlow()

    private val _searchHistory = MutableStateFlow(loadSearchHistory())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _articleSearchHistory = MutableStateFlow(loadArticleSearchHistory())
    val articleSearchHistory: StateFlow<List<String>> = _articleSearchHistory.asStateFlow()

    private val _videoSearchHistory = MutableStateFlow(loadVideoSearchHistory())
    val videoSearchHistory: StateFlow<List<String>> = _videoSearchHistory.asStateFlow()

    private val _playlistOrder = MutableStateFlow(loadPlaylistOrder())
    val playlistOrder: StateFlow<List<String>> = _playlistOrder.asStateFlow()

    @Volatile
    private var activeArticleFeedbackOwnerMid: Long = 0L

    private val _articleFeedback = MutableStateFlow(loadArticleFeedbackFor(0L))
    val articleFeedback: StateFlow<ArticleFeedbackProfile> = _articleFeedback.asStateFlow()

    private val _videoAspectMode = MutableStateFlow(
        VideoAspectMode.fromId(prefs.getString(KEY_VIDEO_ASPECT_MODE, VideoAspectMode.FIT.id))
    )
    val videoAspectMode: StateFlow<VideoAspectMode> = _videoAspectMode.asStateFlow()

    private val _danmakuConfig = MutableStateFlow(loadDanmakuConfig())
    val danmakuConfig: StateFlow<DanmakuConfig> = _danmakuConfig.asStateFlow()

    private val _videoAiThinkingDepth = MutableStateFlow(
        VideoAiThinkingDepth.fromId(prefs.getString(KEY_VIDEO_AI_THINKING_DEPTH, VideoAiThinkingDepth.MEDIUM.id))
    )
    val videoAiThinkingDepth: StateFlow<VideoAiThinkingDepth> = _videoAiThinkingDepth.asStateFlow()

    // Smart Content Reserve & Background Preloading Preferences
    private val _smartPreloadEnabled = MutableStateFlow(prefs.getBoolean(KEY_SMART_PRELOAD_ENABLED, true))
    val smartPreloadEnabled: StateFlow<Boolean> = _smartPreloadEnabled.asStateFlow()

    private val _backgroundPreloadEnabled = MutableStateFlow(prefs.getBoolean(KEY_BG_PRELOAD_ENABLED, true))
    val backgroundPreloadEnabled: StateFlow<Boolean> = _backgroundPreloadEnabled.asStateFlow()

    private val _preloadWifiOnly = MutableStateFlow(prefs.getBoolean(KEY_PRELOAD_WIFI_ONLY, true))
    val preloadWifiOnly: StateFlow<Boolean> = _preloadWifiOnly.asStateFlow()

    private val _preloadPauseOnLowBattery = MutableStateFlow(prefs.getBoolean(KEY_PRELOAD_PAUSE_LOW_BATTERY, true))
    val preloadPauseOnLowBattery: StateFlow<Boolean> = _preloadPauseOnLowBattery.asStateFlow()

    private val _backgroundPreloadIntervalHours = MutableStateFlow(
        sanitizePreloadIntervalHours(prefs.getInt(KEY_BG_PRELOAD_INTERVAL_HOURS, DEFAULT_BG_PRELOAD_INTERVAL_HOURS))
    )
    val backgroundPreloadIntervalHours: StateFlow<Int> = _backgroundPreloadIntervalHours.asStateFlow()

    // Live streaming settings
    private val _twitchWorkerBaseUrl = MutableStateFlow(loadMigratedTwitchWorkerBaseUrl())
    val twitchWorkerBaseUrl: StateFlow<String> = _twitchWorkerBaseUrl.asStateFlow()

    private val _twitchLanguageFilter = MutableStateFlow(prefs.getString(KEY_TWITCH_LANGUAGE_FILTER, "all").orEmpty())
    val twitchLanguageFilter: StateFlow<String> = _twitchLanguageFilter.asStateFlow()

    private val _twitchChatAiTranslateEnabled = MutableStateFlow(prefs.getBoolean(KEY_TWITCH_CHAT_AI_TRANSLATE, false))
    val twitchChatAiTranslateEnabled: StateFlow<Boolean> = _twitchChatAiTranslateEnabled.asStateFlow()

    private val _twitchQualityPreference = MutableStateFlow(prefs.getString(KEY_TWITCH_QUALITY_PREF, "auto").orEmpty().ifBlank { "auto" })
    val twitchQualityPreference: StateFlow<String> = _twitchQualityPreference.asStateFlow()

    private val _twitchAudioPreference = MutableStateFlow(prefs.getString(KEY_TWITCH_AUDIO_PREF, "remember_last").orEmpty().ifBlank { "remember_last" })
    val twitchAudioPreference: StateFlow<String> = _twitchAudioPreference.asStateFlow()

    // First use defaults to UNMUTED (false) — never forces muted by default!
    private val _twitchLastMuted = MutableStateFlow(prefs.getBoolean(KEY_TWITCH_LAST_MUTED, false))
    val twitchLastMuted: StateFlow<Boolean> = _twitchLastMuted.asStateFlow()

    // Multi-platform Graphic Feed settings
    private val _enabledFeedPlatforms = MutableStateFlow(loadEnabledFeedPlatforms())
    val enabledFeedPlatforms: StateFlow<Set<String>> = _enabledFeedPlatforms.asStateFlow()

    // Empty set = "All enabled platforms"; non-empty = specific filtered platform subset
    private val _selectedFeedFilterPlatforms = MutableStateFlow(loadSelectedFeedFilterPlatforms())
    val selectedFeedFilterPlatforms: StateFlow<Set<String>> = _selectedFeedFilterPlatforms.asStateFlow()

    // Last selected platform(s) inside the dedicated 「其他」 third-party channel (empty = 全部来源 / 综合推荐)
    private val _otherChannelSelectedPlatforms = MutableStateFlow(loadOtherChannelSelectedPlatforms())
    val otherChannelSelectedPlatforms: StateFlow<Set<String>> = _otherChannelSelectedPlatforms.asStateFlow()

    // Legacy single-id mirror for backward compatibility
    private val _otherChannelPlatformId = MutableStateFlow(prefs.getString(KEY_OTHER_CHANNEL_PLATFORM_ID, "").orEmpty())
    val otherChannelPlatformId: StateFlow<String> = _otherChannelPlatformId.asStateFlow()

    // Optional user-configured Zhihu Open Platform Access Secret (NEVER hardcoded!)
    private val _zhihuAccessSecret = MutableStateFlow(prefs.getString(KEY_ZHIHU_ACCESS_SECRET, "").orEmpty())
    val zhihuAccessSecret: StateFlow<String> = _zhihuAccessSecret.asStateFlow()

    private val _zhihuHotEnabled = MutableStateFlow(prefs.getBoolean(KEY_ZHIHU_HOT_ENABLED, true))
    val zhihuHotEnabled: StateFlow<Boolean> = _zhihuHotEnabled.asStateFlow()

    private val _zhihuDailyEnabled = MutableStateFlow(prefs.getBoolean(KEY_ZHIHU_DAILY_ENABLED, true))
    val zhihuDailyEnabled: StateFlow<Boolean> = _zhihuDailyEnabled.asStateFlow()

    private val _zhihuOfficialApiEnabled = MutableStateFlow(prefs.getBoolean(KEY_ZHIHU_OFFICIAL_API_ENABLED, false))
    val zhihuOfficialApiEnabled: StateFlow<Boolean> = _zhihuOfficialApiEnabled.asStateFlow()

    private val _zhihuCustomRssHubUrl = MutableStateFlow(prefs.getString(KEY_ZHIHU_CUSTOM_RSSHUB_URL, "").orEmpty())
    val zhihuCustomRssHubUrl: StateFlow<String> = _zhihuCustomRssHubUrl.asStateFlow()

    private val _zhihuReadingMode = MutableStateFlow(
        com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.fromId(
            prefs.getString(KEY_ZHIHU_READING_MODE, com.bilipure.music.core.feed.zhihu.ZhihuReadingMode.NATIVE_FIRST.id)
        )
    )
    val zhihuReadingMode: StateFlow<com.bilipure.music.core.feed.zhihu.ZhihuReadingMode> = _zhihuReadingMode.asStateFlow()

    private val _zhihuAutoOpenWebOnSummary = MutableStateFlow(prefs.getBoolean(KEY_ZHIHU_AUTO_OPEN_WEB_ON_SUMMARY, false))
    val zhihuAutoOpenWebOnSummary: StateFlow<Boolean> = _zhihuAutoOpenWebOnSummary.asStateFlow()

    // Live Streaming Preferences (isolated from video & graphic search/danmaku)
    private val _liveSearchHistory = MutableStateFlow(loadLiveSearchHistory())
    val liveSearchHistory: StateFlow<List<String>> = _liveSearchHistory.asStateFlow()

    private val _liveDanmakuConfig = MutableStateFlow(loadLiveDanmakuConfig())
    val liveDanmakuConfig: StateFlow<com.bilipure.music.core.live.LiveDanmakuConfig> = _liveDanmakuConfig.asStateFlow()

    // Novel Reader Preferences (isolated typography, theme, TTS, and background update settings)
    private val _novelReaderConfig = MutableStateFlow(loadNovelReaderConfig())
    val novelReaderConfig: StateFlow<com.bilipure.music.core.novel.NovelReaderConfig> = _novelReaderConfig.asStateFlow()

    // Direct Novel Web Sites (opened in MikuMiku's built-in Chromium browser)
    private val _novelWebSites = MutableStateFlow(loadNovelWebSites())
    val novelWebSites: StateFlow<List<com.bilipure.music.core.novel.NovelWebSite>> = _novelWebSites.asStateFlow()

    // In-App Self-Update Preferences
    private val _autoUpdateCheckEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_UPDATE_CHECK_ENABLED, true))
    val autoUpdateCheckEnabled: StateFlow<Boolean> = _autoUpdateCheckEnabled.asStateFlow()

    private val _updateSourcePreference = MutableStateFlow(
        UpdateSourcePreference.fromId(prefs.getString(KEY_UPDATE_SOURCE_PREF, UpdateSourcePreference.AUTO.id))
    )
    val updateSourcePreference: StateFlow<UpdateSourcePreference> = _updateSourcePreference.asStateFlow()

    private val _updatePackageVariant = MutableStateFlow(
        UpdatePackageVariant.fromId(prefs.getString(KEY_UPDATE_PACKAGE_VARIANT, UpdatePackageVariant.LITE.id))
    )
    val updatePackageVariant: StateFlow<UpdatePackageVariant> = _updatePackageVariant.asStateFlow()

    private val _ignoredUpdateVersionCode = MutableStateFlow(prefs.getLong(KEY_IGNORED_UPDATE_VERSION_CODE, 0L))
    val ignoredUpdateVersionCode: StateFlow<Long> = _ignoredUpdateVersionCode.asStateFlow()

    private val _deepSeekApiKey = MutableStateFlow(prefs.getString(KEY_DEEPSEEK_API_KEY, "").orEmpty())
    val deepSeekApiKey: StateFlow<String> = _deepSeekApiKey.asStateFlow()

    private val _deepSeekBaseUrl = MutableStateFlow(
        prefs.getString(KEY_DEEPSEEK_BASE_URL, DEFAULT_DEEPSEEK_BASE_URL).orEmpty()
            .ifBlank { DEFAULT_DEEPSEEK_BASE_URL }
    )
    val deepSeekBaseUrl: StateFlow<String> = _deepSeekBaseUrl.asStateFlow()

    private val _deepSeekModel = MutableStateFlow(
        DeepSeekModel.fromId(prefs.getString(KEY_DEEPSEEK_MODEL, DeepSeekModel.V4_FLASH.id))
    )
    val deepSeekModel: StateFlow<DeepSeekModel> = _deepSeekModel.asStateFlow()

    private val _videoAiModel = MutableStateFlow(
        DeepSeekModel.fromId(
            prefs.getString(KEY_VIDEO_AI_MODEL, null)
                ?: prefs.getString(KEY_DEEPSEEK_MODEL, DeepSeekModel.V4_FLASH.id)
        )
    )
    val videoAiModel: StateFlow<DeepSeekModel> = _videoAiModel.asStateFlow()

    private val _deepSeekCustomModel = MutableStateFlow(
        prefs.getString(KEY_DEEPSEEK_CUSTOM_MODEL, "").orEmpty()
    )
    val deepSeekCustomModel: StateFlow<String> = _deepSeekCustomModel.asStateFlow()

    fun setTheme(theme: AppThemeId) {
        val modeKey = if (theme.isDark) KEY_LAST_DARK_THEME else KEY_LAST_LIGHT_THEME
        prefs.edit().putString(KEY_THEME, theme.id).putString(modeKey, theme.id).apply()
        _themeId.value = theme
    }

    fun toggleDarkMode() {
        setTheme(_themeId.value.toggledMode())
    }

    fun setLanguage(lang: AppLanguage) {
        _language.value = lang
        prefs.edit().putString(KEY_LANGUAGE, lang.id).apply()
    }

    fun setPlayerStyle(style: PlayerStyle) {
        _playerStyle.value = style
        prefs.edit().putString(KEY_PLAYER_STYLE, style.id).apply()
    }

    fun setAudioQuality(quality: AudioQuality) {
        _audioQuality.value = quality
        prefs.edit().putString(KEY_QUALITY, quality.id).apply()
    }

    fun setCleanTitleEnabled(enabled: Boolean) {
        _cleanTitleEnabled.value = enabled
        prefs.edit().putBoolean(KEY_CLEAN_TITLE, enabled).apply()
    }

    fun setShowLyricTranslation(enabled: Boolean) {
        _showLyricTranslation.value = enabled
        prefs.edit().putBoolean(KEY_LYRIC_TRANSLATION, enabled).apply()
    }

    fun setAutoPlayNext(enabled: Boolean) {
        _autoPlayNext.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_PLAY_NEXT, enabled).apply()
    }

    fun setVolumeHapticEnabled(enabled: Boolean) {
        _volumeHapticEnabled.value = enabled
        prefs.edit().putBoolean(KEY_VOLUME_HAPTIC, enabled).apply()
    }

    fun setSeekHapticEnabled(enabled: Boolean) {
        _seekHapticEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SEEK_HAPTIC, enabled).apply()
    }

    fun setAutoAiLyrics(enabled: Boolean) {
        _autoAiLyrics.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_AI_LYRICS, enabled).apply()
    }

    fun setAmbientBgEnabled(enabled: Boolean) {
        _ambientBgEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AMBIENT_BG, enabled).apply()
    }

    fun setGlassEffectEnabled(enabled: Boolean) {
        _glassEffectEnabled.value = enabled
        prefs.edit().putBoolean(KEY_GLASS_EFFECT, enabled).apply()
    }

    fun setReducedMotionEnabled(enabled: Boolean) {
        _reducedMotionEnabled.value = enabled
        prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
    }

    fun setSplashDurationMs(ms: Int) {
        val clamped = ms.coerceIn(800, 4000)
        _splashDurationMs.value = clamped
        prefs.edit().putInt(KEY_SPLASH_DURATION_MS, clamped).apply()
    }

    fun setSplashCustomImagePath(path: String) {
        _splashCustomImagePath.value = path
        prefs.edit().putString(KEY_SPLASH_IMAGE_PATH, path).apply()
    }

    fun setSplashCustomSlogan(slogan: String) {
        val clean = slogan.trim()
        _splashCustomSlogan.value = clean
        prefs.edit().putString(KEY_SPLASH_SLOGAN, clean).apply()
    }

    fun setSplashShowLogo(show: Boolean) {
        _splashShowLogo.value = show
        prefs.edit().putBoolean(KEY_SPLASH_SHOW_LOGO, show).apply()
    }

    fun setSplashShowSlogan(show: Boolean) {
        _splashShowSlogan.value = show
        prefs.edit().putBoolean(KEY_SPLASH_SHOW_SLOGAN, show).apply()
    }

    fun setSplashHapticEnabled(enabled: Boolean) {
        _splashHapticEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SPLASH_HAPTIC, enabled).apply()
    }

    fun setSplashBuiltInMode(mode: String) {
        val clean = mode.trim().ifBlank { DEFAULT_SPLASH_BUILTIN_MODE }
        _splashBuiltInMode.value = clean
        prefs.edit().putString(KEY_SPLASH_BUILTIN_MODE, clean).apply()
    }

    /**
     * Atomically returns the current splash rotation index and advances the persisted pointer
     * for the next launch / preview so all built-in splashes play in turn.
     */
    fun consumeNextSplashRotationIndex(total: Int): Int {
        if (total <= 1) return 0
        val current = prefs.getInt(KEY_SPLASH_ROTATION_INDEX, 0).let { ((it % total) + total) % total }
        val next = (current + 1) % total
        _splashRotationIndex.value = next
        prefs.edit().putInt(KEY_SPLASH_ROTATION_INDEX, next).apply()
        return current
    }

    fun setPlayMode(mode: PlayMode) {
        _playMode.value = mode
        prefs.edit().putInt(KEY_PLAY_MODE, mode.ordinal).apply()
    }

    fun setRoamMode(mode: RoamMode) {
        _roamMode.value = mode
        prefs.edit().putString(KEY_ROAM_MODE, mode.id).apply()
    }

    fun setEqEnabled(enabled: Boolean) {
        _eqEnabled.value = enabled
        prefs.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }

    fun setEqPreset(preset: EqPreset) {
        _eqPreset.value = preset
        prefs.edit().putString(KEY_EQ_PRESET, preset.id).apply()
    }

    fun setLoudnessNormalizationEnabled(enabled: Boolean) {
        _loudnessNormalizationEnabled.value = enabled
        prefs.edit().putBoolean(KEY_LOUDNESS_NORM_ENABLED, enabled).apply()
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val allowed = if (seconds in setOf(0, 1, 2, 3, 5, 8)) seconds else 0
        _crossfadeSeconds.value = allowed
        prefs.edit().putInt(KEY_CROSSFADE_SECONDS, allowed).apply()
    }

    fun saveCustomEqLevels(levels: List<Int>) {
        prefs.edit().putString(KEY_EQ_CUSTOM_BANDS, levels.joinToString(",")).apply()
    }

    fun loadCustomEqLevels(): List<Int> {
        val raw = prefs.getString(KEY_EQ_CUSTOM_BANDS, null) ?: return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }

    fun addSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val updated = (listOf(trimmed) + _searchHistory.value.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(15)
        _searchHistory.value = updated
        prefs.edit().putString(KEY_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun removeSearchQuery(query: String) {
        val updated = _searchHistory.value.filterNot { it == query }
        _searchHistory.value = updated
        prefs.edit().putString(KEY_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        prefs.edit().remove(KEY_SEARCH_HISTORY).apply()
    }

    fun addArticleSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val updated = (listOf(trimmed) + _articleSearchHistory.value.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(15)
        _articleSearchHistory.value = updated
        prefs.edit().putString(KEY_ARTICLE_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun removeArticleSearchQuery(query: String) {
        val updated = _articleSearchHistory.value.filterNot { it == query }
        _articleSearchHistory.value = updated
        prefs.edit().putString(KEY_ARTICLE_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun clearArticleSearchHistory() {
        _articleSearchHistory.value = emptyList()
        prefs.edit().remove(KEY_ARTICLE_SEARCH_HISTORY).apply()
    }

    fun addVideoSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val updated = (listOf(trimmed) + _videoSearchHistory.value.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(15)
        _videoSearchHistory.value = updated
        prefs.edit().putString(KEY_VIDEO_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun removeVideoSearchQuery(query: String) {
        val updated = _videoSearchHistory.value.filterNot { it == query }
        _videoSearchHistory.value = updated
        prefs.edit().putString(KEY_VIDEO_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun clearVideoSearchHistory() {
        _videoSearchHistory.value = emptyList()
        prefs.edit().remove(KEY_VIDEO_SEARCH_HISTORY).apply()
    }

    fun setPlaylistOrder(keys: List<String>) {
        val clean = keys.distinct()
        _playlistOrder.value = clean
        prefs.edit().putString(KEY_PLAYLIST_ORDER, json.encodeToString(clean)).apply()
    }

    private fun loadPlaylistOrder(): List<String> {
        val raw = prefs.getString(KEY_PLAYLIST_ORDER, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    fun setDeepSeekConfig(
        apiKey: String,
        baseUrl: String,
        model: DeepSeekModel,
        customModelId: String = "",
        providerSlot: String = detectProviderSlot(baseUrl),
    ) {
        val cleanKey = apiKey.trim()
        val cleanUrl = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_DEEPSEEK_BASE_URL }
        val cleanCustom = customModelId.trim()
        _deepSeekApiKey.value = cleanKey
        _deepSeekBaseUrl.value = cleanUrl
        _deepSeekModel.value = model
        _deepSeekCustomModel.value = cleanCustom
        prefs.edit()
            .putString(KEY_DEEPSEEK_API_KEY, cleanKey)
            .putString(KEY_DEEPSEEK_BASE_URL, cleanUrl)
            .putString(KEY_DEEPSEEK_MODEL, model.id)
            .putString(KEY_DEEPSEEK_CUSTOM_MODEL, cleanCustom)
            .putString("$KEY_AI_PROVIDER_KEY_PREFIX$providerSlot", cleanKey)
            .apply()
    }

    fun getAiProviderApiKey(providerSlot: String): String {
        val stored = prefs.getString("$KEY_AI_PROVIDER_KEY_PREFIX$providerSlot", null)
        if (stored != null) return stored
        // Backwards-compatible migration for existing saved key: only bind it to its own provider slot
        val currentSlot = detectProviderSlot(_deepSeekBaseUrl.value)
        return if (providerSlot == currentSlot) _deepSeekApiKey.value else ""
    }

    fun setAiProviderApiKey(providerSlot: String, apiKey: String) {
        prefs.edit().putString("$KEY_AI_PROVIDER_KEY_PREFIX$providerSlot", apiKey.trim()).apply()
    }

    private fun detectProviderSlot(url: String): String {
        val lower = url.trim().lowercase()
        return when {
            lower.isBlank() || lower.contains("deepseek.com") -> "DEEPSEEK"
            lower.contains("dashscope.aliyuncs.com") -> "QWEN"
            lower.contains("bigmodel.cn") -> "ZHIPU"
            lower.contains("moonshot.cn") -> "KIMI"
            lower.contains("minimax") -> "MINIMAX"
            lower.contains("siliconflow.cn") -> "SILICONFLOW"
            lower.contains("api.openai.com") -> "OPENAI"
            else -> "CUSTOM"
        }
    }

    fun effectiveDeepSeekModelId(): String =
        _deepSeekCustomModel.value.trim().ifBlank { _deepSeekModel.value.id }

    fun effectiveDeepSeekModelLabel(): String =
        _deepSeekCustomModel.value.trim().ifBlank { _deepSeekModel.value.displayName }

    fun hasDeepSeekKey(): Boolean = _deepSeekApiKey.value.isNotBlank()

    fun saveExternalSessionJson(platformId: String, rawJson: String) {
        prefs.edit().putString("$KEY_EXTERNAL_SESSION_PREFIX$platformId", rawJson).apply()
    }

    fun loadExternalSessionJson(platformId: String): String? =
        prefs.getString("$KEY_EXTERNAL_SESSION_PREFIX$platformId", null)?.takeIf { it.isNotBlank() }

    fun clearExternalSessionJson(platformId: String) {
        prefs.edit().remove("$KEY_EXTERNAL_SESSION_PREFIX$platformId").apply()
    }

    private fun loadSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadArticleSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_ARTICLE_SEARCH_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadVideoSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_VIDEO_SEARCH_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun articleFeedbackKeyFor(ownerMid: Long): String =
        "${KEY_ARTICLE_FEEDBACK_SCOPED_PREFIX}${ownerMid.coerceAtLeast(0L)}"

    /**
     * Switches the active StateFlow view of [articleFeedback] to the specified Bilibili account scope
     * (guest = 0L). Legacy global [KEY_ARTICLE_FEEDBACK] is NEVER auto-copied across accounts and is
     * never deleted, preventing cross-account preference leakage.
     */
    fun switchArticleFeedbackAccount(ownerMid: Long): ArticleFeedbackProfile {
        val cleanOwner = ownerMid.coerceAtLeast(0L)
        activeArticleFeedbackOwnerMid = cleanOwner
        val loaded = loadArticleFeedbackFor(cleanOwner)
        _articleFeedback.value = loaded
        return loaded
    }

    fun articleFeedbackFor(ownerMid: Long): ArticleFeedbackProfile =
        loadArticleFeedbackFor(ownerMid.coerceAtLeast(0L))

    /**
     * Safe legacy migration helper: if the user explicitly claims legacy global feedback for a verified
     * owner account (only once, never copied to other accounts), moves it into that owner's scope
     * while preserving the legacy backup key on disk.
     */
    fun migrateLegacyArticleFeedbackToOwnerIfEmpty(ownerMid: Long): Boolean {
        val cleanOwner = ownerMid.coerceAtLeast(0L)
        if (prefs.getBoolean(KEY_ARTICLE_FEEDBACK_LEGACY_CLAIMED, false)) return false
        val scopedKey = articleFeedbackKeyFor(cleanOwner)
        if (prefs.contains(scopedKey)) return false
        val legacyRaw = prefs.getString(KEY_ARTICLE_FEEDBACK, null) ?: return false
        val parsed = runCatching { json.decodeFromString<ArticleFeedbackProfile>(legacyRaw) }.getOrNull()
            ?: return false
        prefs.edit()
            .putString(scopedKey, json.encodeToString(parsed))
            .putBoolean(KEY_ARTICLE_FEEDBACK_LEGACY_CLAIMED, true)
            .apply()
        if (activeArticleFeedbackOwnerMid == cleanOwner) {
            _articleFeedback.value = parsed
        }
        return true
    }

    private fun loadArticleFeedbackFor(ownerMid: Long): ArticleFeedbackProfile {
        val raw = prefs.getString(articleFeedbackKeyFor(ownerMid), null) ?: return ArticleFeedbackProfile()
        return runCatching { json.decodeFromString<ArticleFeedbackProfile>(raw) }
            .getOrDefault(ArticleFeedbackProfile())
    }

    private fun persistArticleFeedbackFor(ownerMid: Long, profile: ArticleFeedbackProfile) {
        val cleanOwner = ownerMid.coerceAtLeast(0L)
        prefs.edit().putString(articleFeedbackKeyFor(cleanOwner), json.encodeToString(profile)).apply()
        if (activeArticleFeedbackOwnerMid == cleanOwner) {
            _articleFeedback.value = profile
        }
    }

    fun applyArticleFeedbackFor(
        ownerMid: Long,
        hideArticleId: Long? = null,
        hideGlobalId: String? = null,
        addLikedTags: List<String> = emptyList(),
        addLikedAuthors: List<String> = emptyList(),
        addDislikedTags: List<String> = emptyList(),
        addDislikedAuthors: List<String> = emptyList(),
        addDislikedReasons: List<String> = emptyList(),
        addMutedKeyword: String? = null,
        addReducedPlatform: String? = null,
    ): ArticleFeedbackProfile {
        val cleanOwner = ownerMid.coerceAtLeast(0L)
        val cur = loadArticleFeedbackFor(cleanOwner)
        val cleanLikedTags = addLikedTags.map { it.trim() }.filter { it.isNotBlank() }
        val cleanLikedAuthors = addLikedAuthors.map { it.trim() }.filter { it.isNotBlank() }
        val cleanDislikedTags = addDislikedTags.map { it.trim() }.filter { it.isNotBlank() }
        val cleanDislikedAuthors = addDislikedAuthors.map { it.trim() }.filter { it.isNotBlank() }
        val cleanReasons = addDislikedReasons.map { it.trim() }.filter { it.isNotBlank() }
        val cleanKeyword = addMutedKeyword?.trim()?.take(20)?.takeIf { it.isNotBlank() }
        val cleanReducedPlat = addReducedPlatform?.trim()?.takeIf { it.isNotBlank() }

        val newLikedTags = (cleanLikedTags + cur.likedTags.filterNot { it in cleanDislikedTags }).distinct().take(24)
        val newLikedAuthors = (cleanLikedAuthors + cur.likedAuthors.filterNot { it in cleanDislikedAuthors }).distinct().take(20)
        val newDislikedTags = (cleanDislikedTags + cur.dislikedTags.filterNot { it in cleanLikedTags }).distinct().take(24)
        val newDislikedAuthors = (cleanDislikedAuthors + cur.dislikedAuthors.filterNot { it in cleanLikedAuthors }).distinct().take(24)
        val newReasons = (cleanReasons + cur.dislikedReasons).distinct().take(12)
        val newKeywords = (listOfNotNull(cleanKeyword) + cur.mutedKeywords).distinct().take(30)
        val newHidden = (listOfNotNull(hideArticleId) + cur.hiddenArticleIds).distinct().take(120)
        val newHiddenGlobals = (listOfNotNull(hideGlobalId?.takeIf { it.isNotBlank() }) + cur.hiddenGlobalIds).distinct().take(240)
        val newReducedPlatforms = (listOfNotNull(cleanReducedPlat) + cur.reducedPlatforms).distinct().take(8)

        val updated = ArticleFeedbackProfile(
            likedTags = newLikedTags,
            likedAuthors = newLikedAuthors,
            dislikedTags = newDislikedTags,
            dislikedAuthors = newDislikedAuthors,
            mutedKeywords = newKeywords,
            dislikedReasons = newReasons,
            hiddenArticleIds = newHidden,
            hiddenGlobalIds = newHiddenGlobals,
            reducedPlatforms = newReducedPlatforms,
        )
        persistArticleFeedbackFor(cleanOwner, updated)
        return updated
    }

    fun applyArticleFeedback(
        hideArticleId: Long? = null,
        hideGlobalId: String? = null,
        addLikedTags: List<String> = emptyList(),
        addLikedAuthors: List<String> = emptyList(),
        addDislikedTags: List<String> = emptyList(),
        addDislikedAuthors: List<String> = emptyList(),
        addDislikedReasons: List<String> = emptyList(),
        addMutedKeyword: String? = null,
        addReducedPlatform: String? = null,
    ) {
        applyArticleFeedbackFor(
            ownerMid = activeArticleFeedbackOwnerMid,
            hideArticleId = hideArticleId,
            hideGlobalId = hideGlobalId,
            addLikedTags = addLikedTags,
            addLikedAuthors = addLikedAuthors,
            addDislikedTags = addDislikedTags,
            addDislikedAuthors = addDislikedAuthors,
            addDislikedReasons = addDislikedReasons,
            addMutedKeyword = addMutedKeyword,
            addReducedPlatform = addReducedPlatform,
        )
    }

    fun removeArticleFeedbackItem(
        likedTag: String? = null,
        dislikedTag: String? = null,
        dislikedAuthor: String? = null,
        mutedKeyword: String? = null,
        ownerMid: Long = activeArticleFeedbackOwnerMid,
    ) {
        val cleanOwner = ownerMid.coerceAtLeast(0L)
        val cur = loadArticleFeedbackFor(cleanOwner)
        persistArticleFeedbackFor(
            cleanOwner,
            cur.copy(
                likedTags = if (likedTag != null) cur.likedTags.filterNot { it == likedTag } else cur.likedTags,
                dislikedTags = if (dislikedTag != null) cur.dislikedTags.filterNot { it == dislikedTag } else cur.dislikedTags,
                dislikedAuthors = if (dislikedAuthor != null) cur.dislikedAuthors.filterNot { it == dislikedAuthor } else cur.dislikedAuthors,
                mutedKeywords = if (mutedKeyword != null) cur.mutedKeywords.filterNot { it == mutedKeyword } else cur.mutedKeywords,
            )
        )
    }

    fun clearArticleFeedback(ownerMid: Long = activeArticleFeedbackOwnerMid) {
        persistArticleFeedbackFor(ownerMid, ArticleFeedbackProfile())
    }

    // Persistent sliding window of recently seen Bilibili column / dynamic IDs (prevents repeat posts!)
    @Volatile
    private var cachedSeenArticleIds: List<Long> = loadSeenArticleIds()

    private fun loadSeenArticleIds(): List<Long> {
        val raw = prefs.getString(KEY_SEEN_ARTICLE_IDS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<Long>>(raw) }.getOrDefault(emptyList())
    }

    fun getSeenArticleIds(): Set<Long> = cachedSeenArticleIds.toSet()

    fun recordSeenArticleIds(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val merged = (ids.filter { it > 0L } + cachedSeenArticleIds)
            .distinct()
            .take(450)
        cachedSeenArticleIds = merged
        prefs.edit().putString(KEY_SEEN_ARTICLE_IDS, json.encodeToString(merged)).apply()
    }

    fun setStreamCacheLimitMb(limitMb: Int) {
        val clamped = limitMb.coerceIn(0, 20480)
        _streamCacheLimitMb.value = clamped
        prefs.edit().putInt(KEY_STREAM_CACHE_LIMIT_MB, clamped).apply()
    }

    fun setVideoAspectMode(mode: VideoAspectMode) {
        _videoAspectMode.value = mode
        prefs.edit().putString(KEY_VIDEO_ASPECT_MODE, mode.id).apply()
    }

    fun updateDanmakuConfig(config: DanmakuConfig) {
        val sanitized = config.copy(
            areaFraction = config.areaFraction.coerceIn(0.25f, 1.0f),
            fontScale = config.fontScale.coerceIn(0.6f, 1.5f),
            opacity = config.opacity.coerceIn(0.1f, 1.0f),
            speedMultiplier = config.speedMultiplier.coerceIn(0.5f, 2.0f),
        )
        _danmakuConfig.value = sanitized
        prefs.edit().putString(KEY_DANMAKU_CONFIG, json.encodeToString(sanitized)).apply()
    }

    private fun loadDanmakuConfig(): DanmakuConfig {
        val raw = prefs.getString(KEY_DANMAKU_CONFIG, null) ?: return DanmakuConfig()
        return runCatching { json.decodeFromString<DanmakuConfig>(raw) }.getOrDefault(DanmakuConfig())
    }

    fun clearSeenArticleIds() {
        cachedSeenArticleIds = emptyList()
        prefs.edit().remove(KEY_SEEN_ARTICLE_IDS).apply()
    }

    fun getLastAutoUpdateCheckMs(): Long = prefs.getLong(KEY_LAST_AUTO_UPDATE_CHECK_MS, 0L)

    fun setLastAutoUpdateCheckMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_AUTO_UPDATE_CHECK_MS, timestampMs).apply()
    }

    fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        _autoUpdateCheckEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_UPDATE_CHECK_ENABLED, enabled).apply()
    }

    fun setUpdateSourcePreference(source: UpdateSourcePreference) {
        _updateSourcePreference.value = source
        prefs.edit().putString(KEY_UPDATE_SOURCE_PREF, source.id).apply()
    }

    fun setUpdatePackageVariant(variant: UpdatePackageVariant) {
        _updatePackageVariant.value = variant
        prefs.edit().putString(KEY_UPDATE_PACKAGE_VARIANT, variant.id).apply()
    }

    fun setIgnoredUpdateVersionCode(versionCode: Long) {
        val clean = versionCode.coerceAtLeast(0L)
        _ignoredUpdateVersionCode.value = clean
        prefs.edit().putLong(KEY_IGNORED_UPDATE_VERSION_CODE, clean).apply()
    }

    fun getLastFastestUpdateRoute(): UpdateRouteKind? =
        UpdateRouteKind.fromId(prefs.getString(KEY_LAST_FASTEST_UPDATE_ROUTE, null))

    fun getLastUpdateRouteLatencyMs(): Long = prefs.getLong(KEY_LAST_UPDATE_ROUTE_LATENCY_MS, 0L)

    fun saveLastFastestUpdateRoute(route: UpdateRouteKind, latencyMs: Long) {
        prefs.edit()
            .putString(KEY_LAST_FASTEST_UPDATE_ROUTE, route.id)
            .putLong(KEY_LAST_UPDATE_ROUTE_LATENCY_MS, latencyMs.coerceAtLeast(1L))
            .apply()
    }

    fun setVideoAiThinkingDepth(depth: VideoAiThinkingDepth) {
        _videoAiThinkingDepth.value = depth
        prefs.edit().putString(KEY_VIDEO_AI_THINKING_DEPTH, depth.id).apply()
    }

    fun setVideoAiModel(model: DeepSeekModel) {
        _videoAiModel.value = model
        prefs.edit().putString(KEY_VIDEO_AI_MODEL, model.id).apply()
    }

    fun setSmartPreloadEnabled(enabled: Boolean) {
        _smartPreloadEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SMART_PRELOAD_ENABLED, enabled).apply()
    }

    fun setBackgroundPreloadEnabled(enabled: Boolean) {
        _backgroundPreloadEnabled.value = enabled
        prefs.edit().putBoolean(KEY_BG_PRELOAD_ENABLED, enabled).apply()
    }

    fun setPreloadWifiOnly(enabled: Boolean) {
        _preloadWifiOnly.value = enabled
        prefs.edit().putBoolean(KEY_PRELOAD_WIFI_ONLY, enabled).apply()
    }

    fun setPreloadPauseOnLowBattery(enabled: Boolean) {
        _preloadPauseOnLowBattery.value = enabled
        prefs.edit().putBoolean(KEY_PRELOAD_PAUSE_LOW_BATTERY, enabled).apply()
    }

    fun setBackgroundPreloadIntervalHours(hours: Int) {
        val clean = sanitizePreloadIntervalHours(hours)
        _backgroundPreloadIntervalHours.value = clean
        prefs.edit().putInt(KEY_BG_PRELOAD_INTERVAL_HOURS, clean).apply()
    }

    private fun loadEnabledFeedPlatforms(): Set<String> {
        val raw = prefs.getString(KEY_ENABLED_FEED_PLATFORMS, null)
        if (raw.isNullOrBlank()) return com.bilipure.music.core.feed.FeedPlatform.allIds
        val parsed = raw.split(',').map { it.trim() }.filter { it in com.bilipure.music.core.feed.FeedPlatform.allIds }.toSet()
        return parsed.ifEmpty { setOf(com.bilipure.music.core.feed.FeedPlatform.BILIBILI.id) }
    }

    private fun loadSelectedFeedFilterPlatforms(): Set<String> {
        val raw = prefs.getString(KEY_SELECTED_FEED_FILTER_PLATFORMS, null).orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',').map { it.trim() }.filter { it in com.bilipure.music.core.feed.FeedPlatform.allIds }.toSet()
    }

    private fun loadOtherChannelSelectedPlatforms(): Set<String> {
        val raw = prefs.getString(KEY_OTHER_CHANNEL_SELECTED_PLATFORMS, null)
        if (raw != null) {
            if (raw.isBlank()) return emptySet()
            return raw.split(',').map { it.trim() }.filter { it in com.bilipure.music.core.feed.FeedPlatform.thirdPartyIds }.toSet()
        }
        val legacySingle = prefs.getString(KEY_OTHER_CHANNEL_PLATFORM_ID, "").orEmpty().trim()
        return if (legacySingle in com.bilipure.music.core.feed.FeedPlatform.thirdPartyIds) setOf(legacySingle) else emptySet()
    }

    fun setFeedPlatformEnabled(platformId: String, enabled: Boolean) {
        val current = _enabledFeedPlatforms.value.toMutableSet()
        if (enabled) {
            current += platformId
        } else if (current.size > 1) {
            // Keep at least one source enabled so the feed can never become permanently empty
            current -= platformId
        }
        _enabledFeedPlatforms.value = current
        prefs.edit().putString(KEY_ENABLED_FEED_PLATFORMS, current.joinToString(",")).apply()
        // Prune disabled platform from active filter subset
        val filtered = _selectedFeedFilterPlatforms.value.intersect(current)
        if (filtered != _selectedFeedFilterPlatforms.value) {
            setSelectedFeedFilterPlatforms(filtered)
        }
        val filteredOther = _otherChannelSelectedPlatforms.value.intersect(current)
        if (filteredOther != _otherChannelSelectedPlatforms.value) {
            setOtherChannelSelectedPlatforms(filteredOther)
        }
    }

    fun setSelectedFeedFilterPlatforms(platformIds: Set<String>) {
        val clean = platformIds.intersect(_enabledFeedPlatforms.value)
        _selectedFeedFilterPlatforms.value = clean
        prefs.edit().putString(KEY_SELECTED_FEED_FILTER_PLATFORMS, clean.joinToString(",")).apply()
    }

    fun setOtherChannelSelectedPlatforms(platformIds: Set<String>) {
        val enabledThirdParty = _enabledFeedPlatforms.value.intersect(com.bilipure.music.core.feed.FeedPlatform.thirdPartyIds)
        val clean = platformIds.intersect(enabledThirdParty)
        // If user selected every enabled third-party platform, normalize to empty set ("全部来源")
        val normalized = if (clean.isNotEmpty() && clean == enabledThirdParty) emptySet() else clean
        _otherChannelSelectedPlatforms.value = normalized
        val singleLegacy = if (normalized.size == 1) normalized.first() else ""
        _otherChannelPlatformId.value = singleLegacy
        prefs.edit()
            .putString(KEY_OTHER_CHANNEL_SELECTED_PLATFORMS, normalized.joinToString(","))
            .putString(KEY_OTHER_CHANNEL_PLATFORM_ID, singleLegacy)
            .apply()
    }

    fun setOtherChannelPlatformId(platformId: String) {
        val clean = platformId.trim().takeIf { it in com.bilipure.music.core.feed.FeedPlatform.thirdPartyIds }.orEmpty()
        setOtherChannelSelectedPlatforms(if (clean.isBlank()) emptySet() else setOf(clean))
    }

    private fun loadMigratedTwitchWorkerBaseUrl(): String {
        val raw = prefs.getString(KEY_TWITCH_WORKER_BASE_URL, "").orEmpty()
        val resolved = com.bilipure.music.core.live.twitch.TwitchApiService.resolveEffectiveWorkerUrl(raw)
        if (raw.isNotBlank() && resolved.equals(com.bilipure.music.core.live.twitch.TwitchApiService.DEFAULT_OFFICIAL_WORKER_URL, ignoreCase = true)) {
            // Migrate any legacy official workers.dev URL cleanly to default (empty stored value = official default)
            prefs.edit().putString(KEY_TWITCH_WORKER_BASE_URL, "").apply()
        }
        return resolved
    }

    fun setTwitchWorkerBaseUrl(url: String) {
        val resolved = com.bilipure.music.core.live.twitch.TwitchApiService.resolveEffectiveWorkerUrl(url)
        _twitchWorkerBaseUrl.value = resolved
        val toStore = if (resolved.equals(com.bilipure.music.core.live.twitch.TwitchApiService.DEFAULT_OFFICIAL_WORKER_URL, ignoreCase = true)) {
            ""
        } else {
            resolved
        }
        prefs.edit().putString(KEY_TWITCH_WORKER_BASE_URL, toStore).apply()
    }

    fun setTwitchLanguageFilter(langId: String) {
        val clean = langId.trim().ifBlank { "all" }
        _twitchLanguageFilter.value = clean
        prefs.edit().putString(KEY_TWITCH_LANGUAGE_FILTER, clean).apply()
    }

    fun setTwitchChatAiTranslateEnabled(enabled: Boolean) {
        _twitchChatAiTranslateEnabled.value = enabled
        prefs.edit().putBoolean(KEY_TWITCH_CHAT_AI_TRANSLATE, enabled).apply()
    }

    fun setTwitchQualityPreference(prefId: String) {
        val clean = prefId.trim().lowercase().ifBlank { "auto" }
        _twitchQualityPreference.value = clean
        prefs.edit().putString(KEY_TWITCH_QUALITY_PREF, clean).apply()
    }

    fun setTwitchAudioPreference(prefId: String) {
        val clean = prefId.trim().lowercase().ifBlank { "remember_last" }
        _twitchAudioPreference.value = clean
        prefs.edit().putString(KEY_TWITCH_AUDIO_PREF, clean).apply()
    }

    fun setTwitchLastMuted(muted: Boolean) {
        _twitchLastMuted.value = muted
        prefs.edit().putBoolean(KEY_TWITCH_LAST_MUTED, muted).apply()
    }

    fun resetFeedPlatformDefaults() {
        val all = com.bilipure.music.core.feed.FeedPlatform.allIds
        _enabledFeedPlatforms.value = all
        _selectedFeedFilterPlatforms.value = emptySet()
        prefs.edit()
            .putString(KEY_ENABLED_FEED_PLATFORMS, all.joinToString(","))
            .remove(KEY_SELECTED_FEED_FILTER_PLATFORMS)
            .apply()
    }

    fun setZhihuAccessSecret(secret: String) {
        val clean = secret.trim()
        _zhihuAccessSecret.value = clean
        prefs.edit().putString(KEY_ZHIHU_ACCESS_SECRET, clean).apply()
    }

    fun setZhihuHotEnabled(enabled: Boolean) {
        _zhihuHotEnabled.value = enabled
        prefs.edit().putBoolean(KEY_ZHIHU_HOT_ENABLED, enabled).apply()
    }

    fun setZhihuDailyEnabled(enabled: Boolean) {
        _zhihuDailyEnabled.value = enabled
        prefs.edit().putBoolean(KEY_ZHIHU_DAILY_ENABLED, enabled).apply()
    }

    fun setZhihuOfficialApiEnabled(enabled: Boolean) {
        _zhihuOfficialApiEnabled.value = enabled
        prefs.edit().putBoolean(KEY_ZHIHU_OFFICIAL_API_ENABLED, enabled).apply()
    }

    fun setZhihuCustomRssHubUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        _zhihuCustomRssHubUrl.value = clean
        prefs.edit().putString(KEY_ZHIHU_CUSTOM_RSSHUB_URL, clean).apply()
    }

    fun setZhihuReadingMode(mode: com.bilipure.music.core.feed.zhihu.ZhihuReadingMode) {
        _zhihuReadingMode.value = mode
        prefs.edit().putString(KEY_ZHIHU_READING_MODE, mode.id).apply()
    }

    fun setZhihuAutoOpenWebOnSummary(enabled: Boolean) {
        _zhihuAutoOpenWebOnSummary.value = enabled
        prefs.edit().putBoolean(KEY_ZHIHU_AUTO_OPEN_WEB_ON_SUMMARY, enabled).apply()
    }

    fun addLiveSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val updated = (listOf(trimmed) + _liveSearchHistory.value.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(15)
        _liveSearchHistory.value = updated
        prefs.edit().putString(KEY_LIVE_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun removeLiveSearchQuery(query: String) {
        val updated = _liveSearchHistory.value.filterNot { it == query }
        _liveSearchHistory.value = updated
        prefs.edit().putString(KEY_LIVE_SEARCH_HISTORY, json.encodeToString(updated)).apply()
    }

    fun clearLiveSearchHistory() {
        _liveSearchHistory.value = emptyList()
        prefs.edit().remove(KEY_LIVE_SEARCH_HISTORY).apply()
    }

    fun updateLiveDanmakuConfig(config: com.bilipure.music.core.live.LiveDanmakuConfig) {
        val sanitized = config.copy(
            areaFraction = config.areaFraction.coerceIn(0.25f, 1.0f),
            fontScale = config.fontScale.coerceIn(0.65f, 1.5f),
            opacity = config.opacity.coerceIn(0.15f, 1.0f),
            speedMultiplier = config.speedMultiplier.coerceIn(0.5f, 2.0f),
            maxActiveCount = config.maxActiveCount.coerceIn(10, 80),
            blockedKeywords = config.blockedKeywords.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(30),
        )
        _liveDanmakuConfig.value = sanitized
        prefs.edit().putString(KEY_LIVE_DANMAKU_CONFIG, json.encodeToString(sanitized)).apply()
    }

    private fun loadLiveSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_LIVE_SEARCH_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadLiveDanmakuConfig(): com.bilipure.music.core.live.LiveDanmakuConfig {
        val raw = prefs.getString(KEY_LIVE_DANMAKU_CONFIG, null)
            ?: return com.bilipure.music.core.live.LiveDanmakuConfig()
        return runCatching {
            json.decodeFromString<com.bilipure.music.core.live.LiveDanmakuConfig>(raw)
        }.getOrDefault(com.bilipure.music.core.live.LiveDanmakuConfig())
    }

    fun updateNovelReaderConfig(config: com.bilipure.music.core.novel.NovelReaderConfig) {
        val sanitized = config.copy(
            fontSizeSp = config.fontSizeSp.coerceIn(12f, 34f),
            lineHeightMultiplier = config.lineHeightMultiplier.coerceIn(1.2f, 2.5f),
            paragraphSpacingDp = config.paragraphSpacingDp.coerceIn(2f, 32f),
            letterSpacingEm = config.letterSpacingEm.coerceIn(0f, 0.25f),
            firstLineIndentChars = config.firstLineIndentChars.coerceIn(0, 4),
            paddingHorizontalDp = config.paddingHorizontalDp.coerceIn(8f, 48f),
            ttsSpeechRate = config.ttsSpeechRate.coerceIn(0.5f, 2.5f),
            ttsPitch = config.ttsPitch.coerceIn(0.5f, 1.8f),
            updateIntervalHours = config.updateIntervalHours.coerceIn(1, 24),
            maxCacheMb = config.maxCacheMb.coerceIn(20, 1024),
        )
        _novelReaderConfig.value = sanitized
        prefs.edit().putString(KEY_NOVEL_READER_CONFIG, json.encodeToString(sanitized)).apply()
    }

    private fun loadNovelReaderConfig(): com.bilipure.music.core.novel.NovelReaderConfig {
        val raw = prefs.getString(KEY_NOVEL_READER_CONFIG, null)
            ?: return com.bilipure.music.core.novel.NovelReaderConfig()
        return runCatching {
            json.decodeFromString<com.bilipure.music.core.novel.NovelReaderConfig>(raw)
        }.getOrDefault(com.bilipure.music.core.novel.NovelReaderConfig())
    }

    private fun loadNovelWebSites(): List<com.bilipure.music.core.novel.NovelWebSite> {
        val raw = prefs.getString(KEY_NOVEL_WEB_SITES, null)
            ?: return com.bilipure.music.core.novel.NovelWebSite.defaultSites()
        return runCatching {
            json.decodeFromString<List<com.bilipure.music.core.novel.NovelWebSite>>(raw)
        }.getOrElse { com.bilipure.music.core.novel.NovelWebSite.defaultSites() }
    }

    fun upsertNovelWebSite(site: com.bilipure.music.core.novel.NovelWebSite) {
        val normalizedUrl = com.bilipure.music.core.novel.NovelWebSite.normalizeUrl(site.url)
        if (normalizedUrl.isBlank()) return
        val clean = site.copy(
            name = site.name.trim().ifBlank { site.hostLabel },
            url = normalizedUrl,
            note = site.note.trim(),
        )
        val cur = _novelWebSites.value.toMutableList()
        val idx = cur.indexOfFirst { it.id == clean.id }
        if (idx >= 0) cur[idx] = clean else cur.add(0, clean)
        _novelWebSites.value = cur
        prefs.edit().putString(KEY_NOVEL_WEB_SITES, json.encodeToString(cur)).apply()
    }

    fun deleteNovelWebSite(siteId: String) {
        val updated = _novelWebSites.value.filterNot { it.id == siteId }
        _novelWebSites.value = updated
        prefs.edit().putString(KEY_NOVEL_WEB_SITES, json.encodeToString(updated)).apply()
    }

    fun resetNovelWebSites() {
        val defaults = com.bilipure.music.core.novel.NovelWebSite.defaultSites()
        _novelWebSites.value = defaults
        prefs.edit().putString(KEY_NOVEL_WEB_SITES, json.encodeToString(defaults)).apply()
    }

    private fun sanitizePreloadIntervalHours(hours: Int): Int =
        if (hours in setOf(1, 2, 4, 8)) hours else DEFAULT_BG_PRELOAD_INTERVAL_HOURS

    companion object {
        private const val KEY_THEME = "theme_id"
        private const val KEY_LAST_LIGHT_THEME = "last_light_theme_id"
        private const val KEY_LAST_DARK_THEME = "last_dark_theme_id"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_MIGRATED_MAJOR_OBSIDIAN_V1 = "migrated_major_obsidian_v1"
        private const val KEY_MIGRATED_PLAYER_STYLE_PW_V1 = "migrated_player_style_pw_v1"
        private const val KEY_PLAYER_STYLE = "player_style"
        private const val KEY_QUALITY = "audio_quality"
        private const val KEY_QUALITY_DEFAULT_192K_MIGRATED = "audio_quality_default_192k_v1"
        private const val KEY_CLEAN_TITLE = "clean_title_enabled"
        private const val KEY_LYRIC_TRANSLATION = "show_lyric_translation"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_VOLUME_HAPTIC = "volume_haptic_enabled"
        private const val KEY_SEEK_HAPTIC = "seek_haptic_enabled"
        private const val KEY_AUTO_AI_LYRICS = "auto_ai_lyrics"
        private const val KEY_AMBIENT_BG = "ambient_bg_enabled"
        private const val KEY_GLASS_EFFECT = "glass_effect_enabled"
        private const val KEY_REDUCED_MOTION = "reduced_motion_enabled"
        private const val KEY_SPLASH_DURATION_MS = "splash_duration_ms"
        private const val KEY_MIGRATED_SPLASH_2200_V1 = "migrated_splash_2200_v1"
        const val DEFAULT_SPLASH_DURATION_MS = 2200
        private const val KEY_SPLASH_IMAGE_PATH = "splash_custom_image_path"
        private const val KEY_SPLASH_SLOGAN = "splash_custom_slogan"
        private const val KEY_SPLASH_SHOW_LOGO = "splash_show_logo"
        private const val KEY_SPLASH_SHOW_SLOGAN = "splash_show_slogan"
        private const val KEY_SPLASH_HAPTIC = "splash_haptic_enabled"
        private const val KEY_SPLASH_BUILTIN_MODE = "splash_builtin_mode_v1"
        private const val KEY_SPLASH_ROTATION_INDEX = "splash_rotation_index_v1"
        const val DEFAULT_SPLASH_BUILTIN_MODE = "rotate"
        private const val KEY_PLAY_MODE = "play_mode"
        private const val KEY_ROAM_MODE = "roam_mode"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_CUSTOM_BANDS = "eq_custom_bands"
        private const val KEY_LOUDNESS_NORM_ENABLED = "loudness_norm_enabled_v1"
        private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds_v1"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_ARTICLE_SEARCH_HISTORY = "bili_article_search_history"
        private const val KEY_VIDEO_SEARCH_HISTORY = "bili_video_search_history"
        private const val KEY_PLAYLIST_ORDER = "mine_playlist_order"
        private const val KEY_DEEPSEEK_API_KEY = "deepseek_api_key"
        private const val KEY_AI_PROVIDER_KEY_PREFIX = "ai_provider_api_key_"
        private const val KEY_DEEPSEEK_BASE_URL = "deepseek_base_url"
        private const val KEY_DEEPSEEK_MODEL = "deepseek_model"
        private const val KEY_DEEPSEEK_CUSTOM_MODEL = "deepseek_custom_model"
        private const val KEY_EXTERNAL_SESSION_PREFIX = "external_music_session_"
        private const val KEY_ARTICLE_FEEDBACK = "bili_article_feedback_profile"
        private const val KEY_ARTICLE_FEEDBACK_SCOPED_PREFIX = "bili_article_feedback_v2_owner_"
        private const val KEY_ARTICLE_FEEDBACK_LEGACY_CLAIMED = "bili_article_feedback_legacy_claimed_v2"
        private const val KEY_SEEN_ARTICLE_IDS = "bili_seen_article_ids_v1"
        private const val KEY_STREAM_CACHE_LIMIT_MB = "stream_cache_limit_mb_v1"
        private const val KEY_VIDEO_ASPECT_MODE = "little_tv_video_aspect_mode_v1"
        private const val KEY_DANMAKU_CONFIG = "little_tv_danmaku_config_v1"
        private const val KEY_VIDEO_AI_THINKING_DEPTH = "little_tv_ai_thinking_depth_v1"
        private const val KEY_VIDEO_AI_MODEL = "little_tv_ai_model_v1"
        private const val KEY_LAST_AUTO_UPDATE_CHECK_MS = "last_auto_update_check_ms_v1"
        private const val KEY_AUTO_UPDATE_CHECK_ENABLED = "auto_update_check_enabled_v1"
        private const val KEY_UPDATE_SOURCE_PREF = "update_source_pref_v1"
        private const val KEY_UPDATE_PACKAGE_VARIANT = "update_package_variant_v1"
        private const val KEY_IGNORED_UPDATE_VERSION_CODE = "ignored_update_version_code_v1"
        private const val KEY_LAST_FASTEST_UPDATE_ROUTE = "last_fastest_update_route_v1"
        private const val KEY_LAST_UPDATE_ROUTE_LATENCY_MS = "last_update_route_latency_ms_v1"
        private const val KEY_SMART_PRELOAD_ENABLED = "smart_preload_enabled_v1"
        private const val KEY_BG_PRELOAD_ENABLED = "bg_preload_enabled_v1"
        private const val KEY_PRELOAD_WIFI_ONLY = "preload_wifi_only_v1"
        private const val KEY_PRELOAD_PAUSE_LOW_BATTERY = "preload_pause_low_battery_v1"
        private const val KEY_BG_PRELOAD_INTERVAL_HOURS = "bg_preload_interval_hours_v1"
        private const val KEY_ENABLED_FEED_PLATFORMS = "enabled_feed_platforms_v1"
        private const val KEY_SELECTED_FEED_FILTER_PLATFORMS = "selected_feed_filter_platforms_v1"
        private const val KEY_OTHER_CHANNEL_PLATFORM_ID = "other_channel_platform_id_v1"
        private const val KEY_OTHER_CHANNEL_SELECTED_PLATFORMS = "other_channel_selected_platforms_v1"
        private const val KEY_ZHIHU_ACCESS_SECRET = "zhihu_open_access_secret_v1"
        private const val KEY_ZHIHU_HOT_ENABLED = "zhihu_hot_rss_enabled_v1"
        private const val KEY_ZHIHU_DAILY_ENABLED = "zhihu_daily_rss_enabled_v1"
        private const val KEY_ZHIHU_OFFICIAL_API_ENABLED = "zhihu_official_api_enabled_v1"
        private const val KEY_ZHIHU_CUSTOM_RSSHUB_URL = "zhihu_custom_rsshub_url_v1"
        private const val KEY_ZHIHU_READING_MODE = "zhihu_reading_mode_v1"
        private const val KEY_ZHIHU_AUTO_OPEN_WEB_ON_SUMMARY = "zhihu_auto_open_web_on_summary_v1"
        private const val KEY_LIVE_SEARCH_HISTORY = "bili_live_search_history_v1"
        private const val KEY_LIVE_DANMAKU_CONFIG = "bili_live_danmaku_config_v1"
        private const val KEY_TWITCH_WORKER_BASE_URL = "twitch_worker_base_url_v1"
        private const val KEY_TWITCH_LANGUAGE_FILTER = "twitch_language_filter_v1"
        private const val KEY_TWITCH_CHAT_AI_TRANSLATE = "twitch_chat_ai_translate_v1"
        private const val KEY_TWITCH_QUALITY_PREF = "twitch_quality_pref_v1"
        private const val KEY_TWITCH_AUDIO_PREF = "twitch_audio_pref_v1"
        private const val KEY_TWITCH_LAST_MUTED = "twitch_last_muted_v1"
        private const val KEY_NOVEL_READER_CONFIG = "mikumi_novel_reader_config_v1"
        private const val KEY_NOVEL_WEB_SITES = "mikumi_novel_web_sites_v1"
        private const val KEY_SHOW_FOLLOWED_LIVE_CAPSULES = "show_followed_live_capsules_v1"
        private const val KEY_HAS_SEEN_FEATURE_ONBOARDING = "has_seen_feature_onboarding_v1"
        private const val KEY_VIDEO_SUNNY_MODE = "video_floor_sunny_mode_v1"
        private const val KEY_AI_AD_SKIP_ENABLED = "video_ai_ad_skip_enabled_v1"
        private const val KEY_AI_AD_AUTO_SKIP = "video_ai_ad_auto_skip_v1"
        private const val KEY_PINNED_LIVE_CAPSULES = "pinned_live_capsule_keys_v1"
        private const val KEY_DRAWER_QUICK_ACTIONS = "drawer_quick_action_ids_v1"
        const val DEFAULT_BG_PRELOAD_INTERVAL_HOURS = 2
        const val DEFAULT_STREAM_CACHE_LIMIT_MB = 500
        const val DEFAULT_DEEPSEEK_BASE_URL = "https://api.deepseek.com"
    }
}
