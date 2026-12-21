package com.bilipure.music.core.browser

import android.webkit.PermissionRequest

/**
 * Per-site sensitive permission manager (Camera, Microphone, Geolocation).
 * Always verifies persisted per-host decisions first and prompts the user with the real website domain
 * when set to [SitePermissionDecision.ASK].
 */
class BrowserPermissionManager(
    private val database: BrowserDatabase,
) {
    fun getSiteSetting(host: String): BrowserSiteSetting = database.getSiteSetting(host)

    fun saveSiteSetting(setting: BrowserSiteSetting) {
        database.upsertSiteSetting(setting)
    }

    fun listAllSiteSettings(): List<BrowserSiteSetting> = database.listAllSiteSettings()

    fun deleteSiteSetting(host: String) {
        database.deleteSiteSetting(host)
    }

    fun decisionForWebResources(host: String, resources: Array<String>): SitePermissionDecision {
        val setting = database.getSiteSetting(host)
        val decisions = resources.map { res ->
            when (res) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> setting.cameraPermission
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> setting.micPermission
                else -> SitePermissionDecision.ASK
            }
        }
        return when {
            decisions.any { it == SitePermissionDecision.DENY } -> SitePermissionDecision.DENY
            decisions.isNotEmpty() && decisions.all { it == SitePermissionDecision.ALLOW } -> SitePermissionDecision.ALLOW
            else -> SitePermissionDecision.ASK
        }
    }

    fun recordWebResourcesDecision(host: String, resources: Array<String>, granted: Boolean) {
        if (host.isBlank()) return
        val decision = if (granted) SitePermissionDecision.ALLOW else SitePermissionDecision.DENY
        var setting = database.getSiteSetting(host)
        resources.forEach { res ->
            setting = when (res) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> setting.copy(cameraPermission = decision)
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> setting.copy(micPermission = decision)
                else -> setting
            }
        }
        database.upsertSiteSetting(setting)
    }

    fun decisionForGeolocation(host: String): SitePermissionDecision =
        database.getSiteSetting(host).locationPermission

    fun recordGeolocationDecision(host: String, granted: Boolean) {
        if (host.isBlank()) return
        val decision = if (granted) SitePermissionDecision.ALLOW else SitePermissionDecision.DENY
        val setting = database.getSiteSetting(host).copy(locationPermission = decision)
        database.upsertSiteSetting(setting)
    }

    fun friendlyResourceLabels(resources: Array<String>): List<String> = resources.map { res ->
        when (res) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "摄像头"
            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "麦克风"
            PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "受保护媒体播放"
            else -> res.substringAfterLast('.')
        }
    }.distinct()
}
