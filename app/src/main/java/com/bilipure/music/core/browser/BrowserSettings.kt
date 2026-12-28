package com.bilipure.music.core.browser

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Isolated browser settings, reader progress & offline-saved articles store
 * backed by its own SharedPreferences file (`mikumiku_browser_prefs`).
 * Clearing browser settings NEVER touches Bilibili login, music settings, or AI keys.
 */
class BrowserSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<BrowserSettingsState> = _state.asStateFlow()

    private val _savedArticles = MutableStateFlow(loadSavedArticles())
    val savedArticles: StateFlow<List<WebReaderArticle>> = _savedArticles.asStateFlow()

    private fun loadState(): BrowserSettingsState {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null).orEmpty()
        if (raw.isBlank()) return BrowserSettingsState()
        return runCatching { json.decodeFromString<BrowserSettingsState>(raw) }
            .getOrDefault(BrowserSettingsState())
    }

    fun update(transform: (BrowserSettingsState) -> BrowserSettingsState) {
        val next = transform(_state.value)
        _state.value = next
        runCatching {
            prefs.edit().putString(KEY_SETTINGS_JSON, json.encodeToString(next)).apply()
        }
    }

    fun resetDefaults() {
        val defaults = BrowserSettingsState()
        _state.value = defaults
        prefs.edit().putString(KEY_SETTINGS_JSON, json.encodeToString(defaults)).apply()
    }

    fun getCustomAdRules(): String = prefs.getString(KEY_CUSTOM_AD_RULES, "").orEmpty()

    fun saveCustomAdRules(rules: String) {
        prefs.edit().putString(KEY_CUSTOM_AD_RULES, rules).apply()
    }

    /**
     * Persists reader mode scroll progress (item index + pixel offset) per URL across app restarts.
     */
    fun getReaderProgress(url: String): Pair<Int, Int> {
        val key = readerProgressKey(url)
        val raw = prefs.getString(key, null) ?: return 0 to 0
        val parts = raw.split(':')
        val idx = parts.getOrNull(0)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val offset = parts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        return idx to offset
    }

    fun saveReaderProgress(url: String, itemIndex: Int, scrollOffset: Int) {
        if (url.isBlank()) return
        val key = readerProgressKey(url)
        prefs.edit().putString(key, "${itemIndex.coerceAtLeast(0)}:${scrollOffset.coerceAtLeast(0)}").apply()
    }

    /**
     * Offline reader-mode article archive (strictly for user-initiated saves of allowed public pages).
     */
    private fun loadSavedArticles(): List<WebReaderArticle> {
        val raw = prefs.getString(KEY_OFFLINE_ARTICLES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<WebReaderArticle>>(raw) }
            .getOrDefault(emptyList())
    }

    fun saveOfflineArticle(article: WebReaderArticle) {
        val trimmed = article.copy(
            paragraphs = article.paragraphs.take(260),
            blocks = article.blocks.take(280),
            images = article.images.take(40),
        )
        val updated = (listOf(trimmed) + _savedArticles.value.filterNot { it.url == article.url }).take(40)
        _savedArticles.value = updated
        runCatching {
            prefs.edit().putString(KEY_OFFLINE_ARTICLES, json.encodeToString(updated)).apply()
        }
    }

    fun deleteOfflineArticle(url: String) {
        val updated = _savedArticles.value.filterNot { it.url == url }
        _savedArticles.value = updated
        runCatching {
            prefs.edit().putString(KEY_OFFLINE_ARTICLES, json.encodeToString(updated)).apply()
        }
    }

    fun isArticleSavedOffline(url: String): Boolean =
        _savedArticles.value.any { it.url == url }

    private fun readerProgressKey(url: String): String =
        "reader_pos_${url.trim().hashCode().toUInt().toString(16)}"

    companion object {
        private const val PREFS_NAME = "mikumiku_browser_prefs"
        private const val KEY_SETTINGS_JSON = "browser_settings_v1"
        private const val KEY_CUSTOM_AD_RULES = "browser_custom_ad_rules_v1"
        private const val KEY_OFFLINE_ARTICLES = "browser_offline_articles_v1"
    }
}
