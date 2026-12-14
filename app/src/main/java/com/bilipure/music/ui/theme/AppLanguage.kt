package com.bilipure.music.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.bilipure.music.core.ai.PlaylistTabMode
import com.bilipure.music.domain.model.AudioQuality
import com.bilipure.music.domain.model.CommentSortMode
import com.bilipure.music.domain.model.DeepSeekModel
import com.bilipure.music.domain.model.EqPreset
import com.bilipure.music.domain.model.ExactVersionPref
import com.bilipure.music.domain.model.ExternalPlatform
import com.bilipure.music.domain.model.HomeMoodTab
import com.bilipure.music.domain.model.PlayMode
import com.bilipure.music.domain.model.PlayerStyle
import com.bilipure.music.domain.model.RoamMode
import com.bilipure.music.ui.components.MainTab

enum class AppLanguage(
    val id: String,
    val displayName: String,
    val subtitle: String,
) {
    ZH("zh", "简体中文", "默认中文界面"),
    EN("en", "English", "Full English Interface");

    companion object {
        fun fromId(id: String?): AppLanguage =
            entries.firstOrNull { it.id == id } ?: ZH
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ZH }

@Composable
fun tr(zh: String, en: String): String =
    if (LocalAppLanguage.current == AppLanguage.EN) en else zh

fun tr(lang: AppLanguage, zh: String, en: String): String =
    if (lang == AppLanguage.EN) en else zh

@Composable
fun AppThemeId.localizedName(): String = when (this) {
    AppThemeId.PURE_WHITE_CARD -> tr(displayName, "Pure White")
    AppThemeId.DARK -> tr(displayName, "Dark Mode")
    AppThemeId.WHITE_RED -> tr(displayName, "White & Red")
}

@Composable
fun AppThemeId.localizedSubtitle(): String = when (this) {
    AppThemeId.PURE_WHITE_CARD -> tr(subtitle, "Mist Canvas · Sakura Cards")
    AppThemeId.DARK -> tr(subtitle, "Black Canvas · Gray Cards · Violet Accents")
    AppThemeId.WHITE_RED -> tr(subtitle, "White Canvas · Red Accents")
}

@Composable
fun MainTab.localizedLabel(): String = when (this) {
    MainTab.HOME -> tr(label, "Home")
    MainTab.PLAYLIST -> tr(label, "Match")
    MainTab.MINE -> tr(label, "Library")
    MainTab.SETTINGS -> tr(label, "Settings")
}

@Composable
fun HomeMoodTab.localizedLabel(): String = when (this) {
    HomeMoodTab.ALL -> tr(label, "All")
    HomeMoodTab.CHINESE -> tr(label, "C-Pop")
    HomeMoodTab.JAPANESE -> tr(label, "J-Pop")
    HomeMoodTab.INSTRUMENTAL -> tr(label, "Pure")
    HomeMoodTab.LIVE -> tr(label, "Live")
}

@Composable
fun AudioQuality.localizedLabel(): String = when (this) {
    AudioQuality.AUTO -> tr(label, "Auto Best")
    AudioQuality.HI_RES -> tr(label, "Hi-Res Lossless")
    AudioQuality.DOLBY -> tr(label, "Dolby Atmos")
    AudioQuality.HIGH_192K -> tr(label, "High 192K")
    AudioQuality.STANDARD_132K -> tr(label, "Standard 132K")
    AudioQuality.LOW_64K -> tr(label, "Data Saver 64K")
}

@Composable
fun AudioQuality.localizedDesc(): String = when (this) {
    AudioQuality.AUTO -> tr(description, "Automatically select highest available stream")
    AudioQuality.HI_RES -> tr(description, "FLAC lossless audio (Bilibili VIP required)")
    AudioQuality.DOLBY -> tr(description, "Dolby Atmos spatial audio (VIP required)")
    AudioQuality.HIGH_192K -> tr(description, "High-definition AAC 192kbps (Recommended)")
    AudioQuality.STANDARD_132K -> tr(description, "Balanced audio quality and data usage")
    AudioQuality.LOW_64K -> tr(description, "Smooth playback on weak connections")
}

@Composable
fun PlayerStyle.localizedName(): String = when (this) {
    PlayerStyle.PURE_WHITE_CARD -> tr(displayName, "Pure White Card")
    PlayerStyle.VINYL_DISC -> tr(displayName, "Dark Vinyl")
    PlayerStyle.WHITE_VINYL -> tr(displayName, "Pure White Vinyl")
}

@Composable
fun PlayerStyle.localizedSubtitle(): String = when (this) {
    PlayerStyle.PURE_WHITE_CARD -> tr(subtitle, "Pure white gallery frame · sakura pink")
    PlayerStyle.VINYL_DISC -> tr(subtitle, "Dark vinyl disc · silver tonearm")
    PlayerStyle.WHITE_VINYL -> tr(subtitle, "Minimalist matte white turntable")
}

@Composable
fun PlayMode.localizedLabel(): String = when (this) {
    PlayMode.SEQUENCE -> tr(label, "Repeat All")
    PlayMode.REPEAT_ONE -> tr(label, "Repeat One")
    PlayMode.SHUFFLE -> tr(label, "Shuffle")
    PlayMode.HEARTBEAT -> tr(label, "Heartbeat")
}

@Composable
fun RoamMode.localizedLabel(): String = when (this) {
    RoamMode.SIMILAR -> tr(label, "Similar")
    RoamMode.BALANCED -> tr(label, "Balanced")
    RoamMode.EXPLORE -> tr(label, "Explore")
}

@Composable
fun EqPreset.localizedLabel(): String = when (this) {
    EqPreset.FLAT -> tr(label, "Flat")
    EqPreset.VOCAL -> tr(label, "Vocal")
    EqPreset.BASS -> tr(label, "Deep Bass")
    EqPreset.ACG -> tr(label, "ACG Bright")
    EqPreset.NIGHT -> tr(label, "Late Night")
    EqPreset.CUSTOM -> tr(label, "Custom")
}

@Composable
fun CommentSortMode.localizedLabel(): String = when (this) {
    CommentSortMode.HOT -> tr(label, "Top")
    CommentSortMode.LATEST -> tr(label, "Latest")
}

@Composable
fun DeepSeekModel.localizedSubtitle(): String = when (this) {
    DeepSeekModel.V4_FLASH -> tr(subtitle, "V4.1-Flash · Fast 1M context for matching & lyrics")
    DeepSeekModel.V4_PRO -> tr(subtitle, "V4-Pro Flagship · Deep reasoning for curation")
    DeepSeekModel.CHAT_V3 -> tr(subtitle, "Classic chat model, lightweight & reliable")
    DeepSeekModel.REASONER_R1 -> tr(subtitle, "Classic deep reasoning model")
}

@Composable
fun ExternalPlatform.localizedLabel(): String = when (this) {
    ExternalPlatform.NETEASE -> tr(label, "NetEase Music")
    ExternalPlatform.QQ_MUSIC -> tr(label, "QQ Music")
    ExternalPlatform.KUGOU -> tr(label, "KuGou Music")
    ExternalPlatform.TEXT -> tr(label, "Text List")
}

@Composable
fun PlaylistTabMode.localizedLabel(): String = when (this) {
    PlaylistTabMode.PLAYLIST_MATCH -> tr(label, "Playlist Match")
    PlaylistTabMode.EXACT_MATCH -> tr(label, "Exact Match")
}

@Composable
fun PlaylistTabMode.localizedDesc(): String = when (this) {
    PlaylistTabMode.PLAYLIST_MATCH -> tr(desc, "Import NetEase / QQ playlists")
    PlaylistTabMode.EXACT_MATCH -> tr(desc, "Precision single-track source lock")
}

@Composable
fun ExactVersionPref.localizedLabel(): String = when (this) {
    ExactVersionPref.OFFICIAL -> tr(label, "Official")
    ExactVersionPref.SONY_MUSIC_CHINA -> tr(label, "Sony Music CN")
    ExactVersionPref.UNIVERSAL_MUSIC_CHINA -> tr(label, "Universal Music CN")
    ExactVersionPref.HIRES -> tr(label, "Hi-Res")
    ExactVersionPref.PURE -> tr(label, "Pure Audio")
    ExactVersionPref.COVER -> tr(label, "Top Cover")
    ExactVersionPref.INSTRUMENTAL -> tr(label, "Instrumental")
}
