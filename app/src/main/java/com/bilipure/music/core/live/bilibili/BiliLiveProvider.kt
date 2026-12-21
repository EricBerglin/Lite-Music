package com.bilipure.music.core.live.bilibili

import com.bilipure.music.core.live.LiveAnchor
import com.bilipure.music.core.live.LiveCategory
import com.bilipure.music.core.live.LiveDanmakuClient
import com.bilipure.music.core.live.LivePlatform
import com.bilipure.music.core.live.LivePlayInfo
import com.bilipure.music.core.live.LiveProvider
import com.bilipure.music.core.live.LiveRoomDetail
import com.bilipure.music.core.live.LiveRoomPage
import com.bilipure.music.core.live.LiveRoomStatus
import com.bilipure.music.core.live.LiveSearchResult
import com.bilipure.music.core.network.BiliHttpClient

/**
 * Bilibili Live implementation of [LiveProvider].
 */
class BiliLiveProvider(
    private val http: BiliHttpClient,
    val api: BiliLiveApiService = BiliLiveApiService(http),
) : LiveProvider {

    override val platform: LivePlatform = LivePlatform.BILIBILI

    override suspend fun getCategories(): List<LiveCategory> = api.fetchAreas()

    override suspend fun getRecommendedRooms(page: Int): LiveRoomPage = api.fetchRecommendedRooms(page)

    override suspend fun getCategoryRooms(
        parentAreaId: String,
        areaId: String,
        page: Int,
    ): LiveRoomPage = api.fetchCategoryRooms(parentAreaId = parentAreaId, areaId = areaId, page = page)

    override suspend fun searchRoomsAndAnchors(keyword: String, page: Int): LiveSearchResult =
        api.searchLive(keyword = keyword, page = page)

    override suspend fun searchAnchors(keyword: String, page: Int): Pair<List<LiveAnchor>, Boolean> =
        api.searchLiveAnchors(keyword = keyword, page = page)

    override suspend fun getRoomDetail(roomId: String): LiveRoomDetail = api.fetchRoomDetail(roomId)

    override suspend fun getPlayInfo(realRoomId: String, preferredQn: Int): LivePlayInfo =
        api.fetchRoomPlayInfo(realRoomId = realRoomId, preferredQn = preferredQn)

    override suspend fun getLiveStatus(roomId: String): LiveRoomStatus = api.fetchLiveStatus(roomId)

    override suspend fun getAccountFollowingLiveRooms(page: Int): LiveRoomPage =
        api.fetchAccountFollowingLiveRooms(page = page)

    override fun createDanmakuClient(): LiveDanmakuClient =
        BiliLiveDanmakuClient(http.externalClient, http.json)

    override fun parseRoomIdFromInput(rawInput: String): String? =
        BiliLiveApiService.parseRoomIdFromInput(rawInput)
}
