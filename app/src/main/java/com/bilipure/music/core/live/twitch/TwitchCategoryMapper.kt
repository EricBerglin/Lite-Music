package com.bilipure.music.core.live.twitch

import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveSubCategory

/**
 * Maps Twitch official Helix categories (`/games/top`) into MikuMiku's clean Twitch top navigation tabs:
 * 推荐 | 关注 | 游戏 | 聊天 | 音乐 | 虚拟主播 | 更多分类
 */
object TwitchCategoryMapper {
    // Official well-known Twitch Helix Game/Category IDs
    const val GAME_ID_JUST_CHATTING = "509658"
    const val GAME_ID_MUSIC = "26936"
    const val GAME_ID_VTUBERS = "509672" // IRL/VTuber fallback + tag/query filtering
    const val SPECIAL_TAB_GAMES = "__twitch_games__"
    const val SPECIAL_TAB_VTUBER = "__twitch_vtuber__"

    private val NON_GAME_CATEGORY_IDS = setOf(
        GAME_ID_JUST_CHATTING,
        GAME_ID_MUSIC,
        "509672", // IRL
        "509660", // Art
        "509659", // ASMR
        "509663", // Special Events
        "509670", // Science & Technology
        "509671", // Fitness & Health
        "509667", // Food & Drink
        "417752", // Talk Shows & Podcasts
        "518203", // Sports
        "1469308723", // Software and Game Development
    )

    data class TwitchQuickCategory(
        val id: String,
        val labelZh: String,
        val apiGameId: String? = null,
        val searchQueryHint: String? = null,
    )

    val quickTabs: List<TwitchQuickCategory> = listOf(
        TwitchQuickCategory(id = SPECIAL_TAB_GAMES, labelZh = "游戏", apiGameId = null),
        TwitchQuickCategory(id = GAME_ID_JUST_CHATTING, labelZh = "聊天", apiGameId = GAME_ID_JUST_CHATTING),
        TwitchQuickCategory(id = GAME_ID_MUSIC, labelZh = "音乐", apiGameId = GAME_ID_MUSIC),
        TwitchQuickCategory(id = SPECIAL_TAB_VTUBER, labelZh = "虚拟主播", apiGameId = null, searchQueryHint = "VTuber"),
    )

    fun isGameCategory(gameId: String): Boolean =
        gameId.isNotBlank() && gameId !in NON_GAME_CATEGORY_IDS

    fun toLiveCategories(games: List<TwitchGameItem>): List<LiveCategory> {
        val gameSubs = games.filter { isGameCategory(it.id) }.map { g ->
            LiveSubCategory(
                id = g.id,
                parentId = "games",
                name = g.name,
                parentName = "热门游戏",
                picUrl = resolveBoxArtUrl(g.boxArtUrl),
            )
        }
        val entertainmentSubs = games.filterNot { isGameCategory(it.id) }.map { g ->
            LiveSubCategory(
                id = g.id,
                parentId = "lifestyle",
                name = g.name,
                parentName = "聊天与综合",
                picUrl = resolveBoxArtUrl(g.boxArtUrl),
            )
        }
        return buildList {
            if (gameSubs.isNotEmpty()) {
                add(LiveCategory(id = "games", name = "热门游戏", children = gameSubs))
            }
            if (entertainmentSubs.isNotEmpty()) {
                add(LiveCategory(id = "lifestyle", name = "聊天、音乐与生活", children = entertainmentSubs))
            }
        }
    }

    fun resolveThumbnailUrl(template: String, width: Int = 640, height: Int = 360): String =
        template
            .replace("{width}", width.toString())
            .replace("{height}", height.toString())

    fun resolveBoxArtUrl(template: String, width: Int = 216, height: Int = 288): String =
        template
            .replace("{width}", width.toString())
            .replace("{height}", height.toString())
}
