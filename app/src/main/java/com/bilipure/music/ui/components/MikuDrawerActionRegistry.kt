package com.bilipure.music.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.vector.ImageVector

enum class DrawerActionCategory(val label: String) {
    MEDIA("影音发现"),
    PERSONAL("个人内容"),
    READING("阅读与效率"),
    TOOLS("探索工具"),
}

/**
 * Single source of truth for every navigable feature in MikuMiku's redesigned 「更多」 Side Drawer.
 *
 * Persisted strictly by immutable [stableId] (NEVER by localized title or grid position) so
 * app updates, renames, or temporarily unavailable routes never corrupt user customizations.
 */
data class MikuDrawerActionSpec(
    val stableId: String,
    val title: String,
    val subtitle: String = "",
    val icon: ImageVector,
    val category: DrawerActionCategory,
    val requiresBiliLogin: Boolean = false,
    val showInExploreByDefault: Boolean = false,
)

object MikuDrawerActionRegistry {
    const val MAX_QUICK_ACTIONS = 8

    // Stable IDs (immutable persistence keys)
    const val ID_VERTICAL_VIDEO = "vertical_video"
    const val ID_FOLLOWING_UP = "following_up"
    const val ID_ANIME_HUB = "anime_hub"
    const val ID_PLAY_HISTORY = "play_history"
    const val ID_BILI_FAVORITES = "bili_favorites"
    const val ID_AI_PLAYLIST_MATCH = "ai_playlist_match"
    const val ID_NOVEL_READER = "novel_reader"
    const val ID_LIVE_SEARCH = "live_search"

    // Additional real, verified actions users can freely add to their Quick Grid
    const val ID_MUSIC_HOME = "music_home"
    const val ID_POSTS_FEED = "posts_feed"
    const val ID_MESSAGE_CENTER = "message_center"
    const val ID_VIDEO_SEARCH = "video_search"
    const val ID_LOCAL_NOVEL_SHELF = "local_novel_shelf"
    const val ID_Z_LIBRARY = "z_library"
    const val ID_CHANGHENG_FOCUS = "changheng_focus"
    const val ID_KOMI_STORE = "komi_store"
    const val ID_ZHIHU_PLUS = "zhihu_plus"
    const val ID_LIFE_GUIDE = "life_guide"
    const val ID_BROWSER = "browser"

    val ALL_ACTIONS: List<MikuDrawerActionSpec> = listOf(
        MikuDrawerActionSpec(
            stableId = ID_VERTICAL_VIDEO,
            title = "竖屏视频",
            subtitle = "沉浸式上下滑看视频",
            icon = Icons.Outlined.Smartphone,
            category = DrawerActionCategory.MEDIA,
        ),
        MikuDrawerActionSpec(
            stableId = ID_FOLLOWING_UP,
            title = "关注UP",
            subtitle = "查看已关注 UP 主投稿",
            icon = Icons.Outlined.FavoriteBorder,
            category = DrawerActionCategory.PERSONAL,
        ),
        MikuDrawerActionSpec(
            stableId = ID_ANIME_HUB,
            title = "追番区",
            subtitle = "番剧与动画聚合",
            icon = Icons.Outlined.SmartDisplay,
            category = DrawerActionCategory.MEDIA,
        ),
        MikuDrawerActionSpec(
            stableId = ID_PLAY_HISTORY,
            title = "历史记录",
            subtitle = "最近播放记录",
            icon = Icons.Outlined.History,
            category = DrawerActionCategory.PERSONAL,
        ),
        MikuDrawerActionSpec(
            stableId = ID_BILI_FAVORITES,
            title = "我的收藏",
            subtitle = "B 站收藏夹列表",
            icon = Icons.Outlined.BookmarkBorder,
            category = DrawerActionCategory.PERSONAL,
            requiresBiliLogin = true,
        ),
        MikuDrawerActionSpec(
            stableId = ID_AI_PLAYLIST_MATCH,
            title = "歌单匹配",
            subtitle = "AI 智能歌单与歌曲匹配",
            icon = Icons.Outlined.AutoAwesome,
            category = DrawerActionCategory.MEDIA,
        ),
        MikuDrawerActionSpec(
            stableId = ID_NOVEL_READER,
            title = "阅读专区",
            subtitle = "纯净在线阅读线路",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            category = DrawerActionCategory.READING,
        ),
        MikuDrawerActionSpec(
            stableId = ID_LIVE_SEARCH,
            title = "搜索直播",
            subtitle = "全平台直播间与主播搜索",
            icon = Icons.Outlined.Sensors,
            category = DrawerActionCategory.MEDIA,
        ),
        MikuDrawerActionSpec(
            stableId = ID_MUSIC_HOME,
            title = "音乐主页",
            subtitle = "回到一楼音乐播放器",
            icon = Icons.Outlined.MusicNote,
            category = DrawerActionCategory.MEDIA,
        ),
        MikuDrawerActionSpec(
            stableId = ID_POSTS_FEED,
            title = "帖子专栏",
            subtitle = "二楼 X 风格帖子时间流",
            icon = Icons.AutoMirrored.Outlined.Article,
            category = DrawerActionCategory.MEDIA,
        ),
        MikuDrawerActionSpec(
            stableId = ID_MESSAGE_CENTER,
            title = "消息中心",
            subtitle = "B 站私信与互动通知",
            icon = Icons.Outlined.Notifications,
            category = DrawerActionCategory.PERSONAL,
            requiresBiliLogin = true,
        ),
        MikuDrawerActionSpec(
            stableId = ID_VIDEO_SEARCH,
            title = "搜索视频",
            subtitle = "快速检索视频内容",
            icon = Icons.Outlined.Search,
            category = DrawerActionCategory.MEDIA,
        ),
        MikuDrawerActionSpec(
            stableId = ID_LOCAL_NOVEL_SHELF,
            title = "本地书架",
            subtitle = "本地小说与电子书阅读",
            icon = Icons.Outlined.LibraryBooks,
            category = DrawerActionCategory.READING,
        ),
        MikuDrawerActionSpec(
            stableId = ID_KOMI_STORE,
            title = "Komi Store",
            subtitle = "开源应用商店",
            icon = Icons.Outlined.Storefront,
            category = DrawerActionCategory.TOOLS,
            showInExploreByDefault = true,
        ),
        MikuDrawerActionSpec(
            stableId = ID_ZHIHU_PLUS,
            title = "知乎++",
            subtitle = "",
            icon = Icons.AutoMirrored.Outlined.Article,
            category = DrawerActionCategory.TOOLS,
            showInExploreByDefault = true,
        ),
        MikuDrawerActionSpec(
            stableId = ID_Z_LIBRARY,
            title = "Z-Library",
            subtitle = "",
            icon = Icons.Outlined.Explore,
            category = DrawerActionCategory.READING,
            showInExploreByDefault = true,
        ),
        MikuDrawerActionSpec(
            stableId = ID_CHANGHENG_FOCUS,
            title = "常恒专注",
            subtitle = "专注与时间管理",
            icon = Icons.Outlined.Timer,
            category = DrawerActionCategory.READING,
            showInExploreByDefault = true,
        ),
        MikuDrawerActionSpec(
            stableId = ID_LIFE_GUIDE,
            title = "高性价比人生指南",
            subtitle = "",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            category = DrawerActionCategory.TOOLS,
            showInExploreByDefault = true,
        ),
        MikuDrawerActionSpec(
            stableId = ID_BROWSER,
            title = "内置浏览器",
            subtitle = "简洁网页浏览",
            icon = Icons.Outlined.Language,
            category = DrawerActionCategory.TOOLS,
            showInExploreByDefault = true,
        ),
    )

    val DEFAULT_QUICK_IDS: List<String> = listOf(
        ID_VERTICAL_VIDEO,
        ID_FOLLOWING_UP,
        ID_ANIME_HUB,
        ID_PLAY_HISTORY,
        ID_BILI_FAVORITES,
        ID_AI_PLAYLIST_MATCH,
        ID_NOVEL_READER,
        ID_LIVE_SEARCH,
    )

    private val byId: Map<String, MikuDrawerActionSpec> = ALL_ACTIONS.associateBy { it.stableId }

    fun findById(stableId: String): MikuDrawerActionSpec? = byId[stableId]

    /**
     * Resolves a persisted list of stable IDs into valid, deduplicated specs capped at [MAX_QUICK_ACTIONS].
     * Unknown or retired IDs are safely skipped without crashing or wiping valid neighbor entries.
     */
    fun resolveQuickActions(
        savedIds: List<String>?,
        availableIds: Set<String> = byId.keys,
    ): List<MikuDrawerActionSpec> {
        val raw = savedIds ?: DEFAULT_QUICK_IDS
        return raw.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it in availableIds }
            .distinct()
            .mapNotNull { byId[it] }
            .take(MAX_QUICK_ACTIONS)
            .toList()
    }

    /**
     * Candidate pool for the Quick Action Editor (all available actions not currently in [selectedIds]).
     */
    fun availableCandidates(
        selectedIds: List<String>,
        availableIds: Set<String> = byId.keys,
    ): List<MikuDrawerActionSpec> {
        val chosen = selectedIds.toSet()
        return ALL_ACTIONS.filter { it.stableId in availableIds && it.stableId !in chosen }
    }

    /**
     * Explore More single-column items, cleanly suppressing entries the user already pinned into
     * their Quick Grid to avoid cluttered duplication (while remaining fully reachable in Quick Grid & Editor).
     */
    fun resolveExploreItems(
        pinnedQuickIds: Set<String>,
        availableIds: Set<String> = byId.keys,
    ): List<MikuDrawerActionSpec> = ALL_ACTIONS.filter {
        it.showInExploreByDefault && it.stableId in availableIds && it.stableId !in pinnedQuickIds
    }

    /**
     * Pure list-edit helpers used by both the UI editor and unit tests.
     */
    fun addQuickId(current: List<String>, targetId: String): List<String> {
        if (targetId !in byId) return current
        if (targetId in current) return current
        if (current.size >= MAX_QUICK_ACTIONS) return current
        return current + targetId
    }

    fun removeQuickId(current: List<String>, targetId: String): List<String> =
        current.filterNot { it == targetId }

    fun moveQuickId(current: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return current
        val mutable = current.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }
}
