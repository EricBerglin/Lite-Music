package com.bilipure.music.core.browser

/**
 * Per-site sensitive permission manager (Camera, Microphone, Geolocation) for GeckoView Browser.
 * Always verifies persisted per-host decisions first and prompts the user with the real website domain
 * when set to [SitePermissionDecision.ASK]. Zero dependency on `android.webkit.PermissionRequest`.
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

    fun decisionForGeolocation(host: String): SitePermissionDecision =
        database.getSiteSetting(host).locationPermission

    fun saveLocationDecision(host: String, decision: SitePermissionDecision) {
        if (host.isBlank()) return
        val setting = database.getSiteSetting(host).copy(locationPermission = decision)
        database.upsertSiteSetting(setting)
    }

    fun recordGeolocationDecision(host: String, granted: Boolean) {
        saveLocationDecision(host, if (granted) SitePermissionDecision.ALLOW else SitePermissionDecision.DENY)
    }

    fun saveCameraDecision(host: String, decision: SitePermissionDecision) {
        if (host.isBlank()) return
        val setting = database.getSiteSetting(host).copy(cameraPermission = decision)
        database.upsertSiteSetting(setting)
    }

    fun saveMicDecision(host: String, decision: SitePermissionDecision) {
        if (host.isBlank()) return
        val setting = database.getSiteSetting(host).copy(micPermission = decision)
        database.upsertSiteSetting(setting)
    }
}
