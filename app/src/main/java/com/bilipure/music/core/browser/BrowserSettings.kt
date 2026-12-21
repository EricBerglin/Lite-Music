package com.bilipure.music.core.browser

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Isolated browser settings store backed by its own SharedPreferences file (`mikumiku_browser_prefs`).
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

    companion object {
        private const val PREFS_NAME = "mikumiku_browser_prefs"
        private const val KEY_SETTINGS_JSON = "browser_settings_v1"
        private const val KEY_CUSTOM_AD_RULES = "browser_custom_ad_rules_v1"
    }
}
