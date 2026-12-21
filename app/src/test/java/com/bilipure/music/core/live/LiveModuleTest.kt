package com.bilipure.music.core.live

import com.bilipure.music.core.live.bilibili.BiliLiveApiService
import com.bilipure.music.core.live.bilibili.BiliLiveDanmakuClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater

class LiveModuleTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun parseRoomIdFromInput_handlesNumericAndLiveUrls() {
        assertEquals("21496316", BiliLiveApiService.parseRoomIdFromInput("21496316"))
        assertEquals("545", BiliLiveApiService.parseRoomIdFromInput("https://live.bilibili.com/545?from=search"))
        assertEquals("32610594", BiliLiveApiService.parseRoomIdFromInput("http://live.bilibili.com/h5/32610594"))
        assertEquals("6", BiliLiveApiService.parseRoomIdFromInput("live.bilibili.com/blanc/6"))
        assertNull(BiliLiveApiService.parseRoomIdFromInput("英雄联盟直播"))
        assertNull(BiliLiveApiService.parseRoomIdFromInput(""))
    }

    @Test
    fun parseAreasJson_extractsDynamicTwoLevelCategories() {
        val raw = """
            {
              "code": 0,
              "data": [
                {
                  "id": 9,
                  "name": "虚拟主播",
                  "list": [
                    {"id": "371", "parent_id": "9", "name": "虚拟日常", "pic": "//i0.hdslb.com/bfs/vc/a.png"},
                    {"id": "706", "parent_id": "9", "name": "虚拟Singer", "pic": "http://i0.hdslb.com/bfs/vc/b.png"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val areas = BiliLiveApiService.parseAreasJson(json.parseToJsonElement(raw).jsonObject)
        assertEquals(1, areas.size)
        assertEquals("9", areas[0].id)
        assertEquals("虚拟主播", areas[0].name)
        assertEquals(2, areas[0].children.size)
        assertEquals("https://i0.hdslb.com/bfs/vc/a.png", areas[0].children[0].picUrl)
        assertEquals("https://i0.hdslb.com/bfs/vc/b.png", areas[0].children[1].picUrl)
    }

    @Test
    fun parseRoomDetailAndPlayInfo_mapsShortIdAndAuthorizedQualitiesAndLines() {
        val detailRaw = """
            {
              "code": 0,
              "data": {
                "room_info": {
                  "room_id": 32610594,
                  "short_id": 6,
                  "uid": 998877,
                  "title": "深夜电台歌回",
                  "description": "<p>欢迎来听歌</p>",
                  "live_status": 1,
                  "live_start_time": 1766200000,
                  "parent_area_id": 9,
                  "parent_area_name": "虚拟主播",
                  "area_id": 706,
                  "area_name": "虚拟Singer",
                  "online": 12850,
                  "cover": "//i0.hdslb.com/bfs/live/cover.jpg",
                  "is_portrait": 0
                },
                "anchor_info": {
                  "base_info": {
                    "uname": "初音歌姬",
                    "face": "//i0.hdslb.com/bfs/face/avatar.jpg"
                  }
                },
                "watched_show": {
                  "text_small": "2.4万人看过"
                }
              }
            }
        """.trimIndent()
        val detail = BiliLiveApiService.parseRoomDetailJson(json.parseToJsonElement(detailRaw).jsonObject, "6")
        assertNotNull(detail)
        assertEquals("32610594", detail!!.roomId)
        assertEquals("6", detail.shortId)
        assertEquals(LiveRoomStatus.LIVE, detail.status)
        assertEquals("欢迎来听歌", detail.description)
        assertEquals("2.4万人看过", detail.watchedText)
        assertEquals("https://live.bilibili.com/6", detail.roomUrl)

        val playRaw = """
            {
              "code": 0,
              "data": {
                "room_id": 32610594,
                "live_status": 1,
                "playurl_info": {
                  "playurl": {
                    "g_qn_desc": [
                      {"qn": 10000, "desc": "原画"},
                      {"qn": 400, "desc": "蓝光"},
                      {"qn": 250, "desc": "超清"},
                      {"qn": 150, "desc": "高清"}
                    ],
                    "stream": [
                      {
                        "protocol_name": "http_stream",
                        "format": [
                          {
                            "format_name": "flv",
                            "codec": [
                              {
                                "codec_name": "avc",
                                "current_qn": 250,
                                "accept_qn": [250, 150],
                                "base_url": "/live-bvc/123.flv",
                                "url_info": [
                                  {"host": "https://d1--mcdn01.bilivideo.com", "extra": "?k=1"}
                                ]
                              }
                            ]
                          }
                        ]
                      },
                      {
                        "protocol_name": "http_hls",
                        "format": [
                          {
                            "format_name": "fmp4",
                            "codec": [
                              {
                                "codec_name": "avc",
                                "current_qn": 250,
                                "accept_qn": [250, 150],
                                "base_url": "/live-bvc/123/index.m3u8",
                                "url_info": [
                                  {"host": "https://d1--ov-gotcha207.bilivideo.com", "extra": "?k=2"}
                                ]
                              },
                              {
                                "codec_name": "hevc",
                                "current_qn": 250,
                                "accept_qn": [250, 150],
                                "base_url": "/live-bvc/123_hevc/index.m3u8",
                                "url_info": [
                                  {"host": "https://d1--ov-gotcha207.bilivideo.com", "extra": "?k=3"}
                                ]
                              }
                            ]
                          }
                        ]
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val playInfo = BiliLiveApiService.parseRoomPlayInfoJson(json.parseToJsonElement(playRaw).jsonObject, "32610594")
        assertEquals(LiveRoomStatus.LIVE, playInfo.status)
        assertEquals(250, playInfo.currentQn)
        // Must ONLY expose authorized accept_qn (250, 150), NOT unauthenticated 10000/400
        assertEquals(listOf(250, 150), playInfo.qualities.map { it.qn })
        assertEquals(3, playInfo.lines.size)
        assertTrue(playInfo.lines.first { it.protocol == LiveStreamProtocol.HTTP_FLV }.isMcdn)
    }

    @Test
    fun parseSearchLiveJson_stripsHighlightTagsAndOrdersLiveFirst() {
        val raw = """
            {
              "code": 0,
              "data": {
                "result": {
                  "live_room": [
                    {"roomid": 100, "title": "<em class=\"keyword\">测试</em>离线间", "uname": "A", "live_status": 0, "online": 999},
                    {"roomid": 200, "title": "<em class=\"keyword\">测试</em>开播间", "uname": "B", "live_status": 1, "online": 500}
                  ],
                  "live_user": [
                    {"roomid": 300, "uid": 11, "uname": "<em class=\"keyword\">主播</em>甲", "is_live": false, "fans_num": 1000},
                    {"roomid": 400, "uid": 22, "uname": "<em class=\"keyword\">主播</em>乙", "is_live": true, "fans_num": 2000}
                  ]
                }
              }
            }
        """.trimIndent()
        val res = BiliLiveApiService.parseSearchLiveJson(json.parseToJsonElement(raw).jsonObject)
        assertEquals(2, res.rooms.size)
        assertEquals("200", res.rooms[0].roomId)
        assertEquals("测试开播间", res.rooms[0].title)
        assertEquals(2, res.anchors.size)
        assertEquals("400", res.anchors[0].roomId)
        assertEquals("主播乙", res.anchors[0].name)
    }

    @Test
    fun streamSelector_ranksOfficialHlsFmp4FirstAndRespectsCooldownAndAutoStepDown() {
        var now = 1_000_000L
        val selector = LiveStreamSelector(
            hevcHardwareSupportedProvider = { false },
            clockMs = { now },
        )
        val flvMcdn = LiveStreamLine("1", "FLV", "https://mcdn.example/1.flv", "mcdn.example", LiveStreamProtocol.HTTP_FLV, "avc", 250, isMcdn = true)
        val hlsTs = LiveStreamLine("2", "TS", "https://cdn-ts.example/1.m3u8", "cdn-ts.example", LiveStreamProtocol.HLS_TS, "avc", 250, isMcdn = false)
        val hlsFmp4Avc = LiveStreamLine("3", "FMP4-AVC", "https://cdn-a.example/1.m3u8", "cdn-a.example", LiveStreamProtocol.HLS_FMP4, "avc", 250, isMcdn = false)
        val hlsFmp4Hevc = LiveStreamLine("4", "FMP4-HEVC", "https://cdn-h.example/1.m3u8", "cdn-h.example", LiveStreamProtocol.HLS_FMP4, "hevc", 250, isMcdn = false)

        val ranked = selector.rankLines(listOf(flvMcdn, hlsTs, hlsFmp4Hevc, hlsFmp4Avc))
        // HEVC filtered out when device lacks HW HEVC
        assertFalse(ranked.any { it.codec == "hevc" })
        assertEquals("3", ranked[0].id)
        assertEquals("2", ranked[1].id)
        assertEquals("1", ranked[2].id)

        // Failing cdn-a puts it in cooldown -> cdn-ts promoted to top
        selector.recordLineFailure("cdn-a.example")
        val afterFail = selector.rankLines(listOf(flvMcdn, hlsTs, hlsFmp4Avc))
        assertEquals("2", afterFail[0].id)
        assertEquals("3", afterFail.last().id)

        // Auto quality step-down works only when NOT manually locked
        val qualities = listOf(LivePlayQuality(10000, "原画"), LivePlayQuality(400, "蓝光"), LivePlayQuality(250, "超清"))
        assertEquals(400, selector.selectLowerQuality(qualities, 10000, isManualLocked = false)?.qn)
        assertNull(selector.selectLowerQuality(qualities, 10000, isManualLocked = true))
        assertNull(selector.selectLowerQuality(qualities, 250, isManualLocked = false))
    }

    @Test
    fun danmakuClient_decodesPopularityPlainJsonZlibBundleAndStreamEndedSafely() {
        // 1. Heartbeat reply / Popularity packet (op = 3)
        val popBody = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(45678).array()
        val popPacket = BiliLiveDanmakuClient.encodePacket(BiliLiveDanmakuClient.OP_HEARTBEAT_REPLY, popBody, protoVer = 1)
        val popDecoded = BiliLiveDanmakuClient.decodePacket(popPacket, json)
        assertEquals(1, popDecoded.size)
        assertEquals(LiveDanmakuKind.POPULARITY, popDecoded[0].kind)
        assertEquals(45678L, popDecoded[0].popularity)

        // 2. Zlib-compressed bundle (protoVer = 2) containing DANMU_MSG (with escaped quote & medal) + PREPARING
        val danmuJson = """{"cmd":"DANMU_MSG","info":[[0,1,25,16777215],"你好 \"Miku\"!",[12345,"歌迷A"],[12,"初音粉"]]}"""
        val preparingJson = """{"cmd":"PREPARING","roomid":"32610594"}"""
        val sub1 = BiliLiveDanmakuClient.encodePacket(BiliLiveDanmakuClient.OP_NOTIFICATION, danmuJson.toByteArray(Charsets.UTF_8), protoVer = BiliLiveDanmakuClient.PROTO_JSON)
        val sub2 = BiliLiveDanmakuClient.encodePacket(BiliLiveDanmakuClient.OP_NOTIFICATION, preparingJson.toByteArray(Charsets.UTF_8), protoVer = BiliLiveDanmakuClient.PROTO_JSON)
        val combined = sub1 + sub2
        val compressed = zlibCompress(combined)
        val zlibPacket = BiliLiveDanmakuClient.encodePacket(BiliLiveDanmakuClient.OP_NOTIFICATION, compressed, protoVer = BiliLiveDanmakuClient.PROTO_ZLIB)

        val decoded = BiliLiveDanmakuClient.decodePacket(zlibPacket, json)
        assertEquals(2, decoded.size)
        assertEquals(LiveDanmakuKind.CHAT, decoded[0].kind)
        assertEquals("歌迷A", decoded[0].userName)
        assertEquals("你好 \"Miku\"!", decoded[0].text)
        assertEquals("初音粉", decoded[0].medalName)
        assertEquals(12, decoded[0].medalLevel)
        assertEquals(LiveDanmakuKind.STREAM_ENDED, decoded[1].kind)

        // 3. Corrupted / truncated frame returns empty safely without throwing
        assertTrue(BiliLiveDanmakuClient.decodePacket(byteArrayOf(0, 1, 2), json).isEmpty())
    }

    @Test
    fun liveRepository_cachesShortTtlAndPersistsFollowsAndWatchHistory() = runBlocking {
        var now = 10_000L
        var recCalls = 0
        val fakeProvider = object : LiveProvider {
            override val platform = LivePlatform.BILIBILI
            override suspend fun getCategories() = listOf(LiveCategory("9", "虚拟主播"))
            override suspend fun getRecommendedRooms(page: Int): LiveRoomPage {
                recCalls++
                return LiveRoomPage(
                    rooms = listOf(
                        LiveRoom(roomId = "1001", title = "房间A", coverUrl = "", anchorName = "主播A", popularity = 5000),
                        LiveRoom(roomId = "1002", title = "房间B", coverUrl = "", anchorName = "主播B", popularity = 3000),
                    ),
                    hasMore = true,
                    nextPage = page + 1,
                )
            }
            override suspend fun getCategoryRooms(parentAreaId: String, areaId: String, page: Int) = LiveRoomPage(emptyList(), false)
            override suspend fun searchRoomsAndAnchors(keyword: String, page: Int) = LiveSearchResult(emptyList(), emptyList())
            override suspend fun searchAnchors(keyword: String, page: Int) = emptyList<LiveAnchor>() to false
            override suspend fun getRoomDetail(roomId: String) = LiveRoomDetail(roomId = roomId, title = "详情$roomId", anchorName = "主播$roomId", status = LiveRoomStatus.LIVE)
            override suspend fun getPlayInfo(realRoomId: String, preferredQn: Int) = LivePlayInfo(realRoomId, LiveRoomStatus.LIVE, 250, emptyList(), emptyList())
            override suspend fun getLiveStatus(roomId: String) = LiveRoomStatus.LIVE
            override suspend fun getAccountFollowingLiveRooms(page: Int) = LiveRoomPage(emptyList(), false)
            override fun parseRoomIdFromInput(rawInput: String) = BiliLiveApiService.parseRoomIdFromInput(rawInput)
            override fun createDanmakuClient(): LiveDanmakuClient = object : LiveDanmakuClient {
                override val connectionState: StateFlow<LiveDanmakuConnectionState> = MutableStateFlow(LiveDanmakuConnectionState.IDLE)
                override val messages: Flow<LiveDanmakuMessage> = MutableSharedFlow()
                override fun start(auth: LiveDanmakuAuth) = Unit
                override fun stop() = Unit
            }
        }

        val repo = LiveRepository(fakeProvider, InMemoryLiveLocalStore(), clockMs = { now })

        // First fetch hits provider; second within 2 min TTL uses cache
        repo.getRecommendedRooms(page = 1, forceRefresh = false)
        repo.getRecommendedRooms(page = 1, forceRefresh = false)
        assertEquals(1, recCalls)

        // Advance past 2 min TTL -> fetches fresh data
        now += 130_000L
        repo.getRecommendedRooms(page = 1, forceRefresh = false)
        assertEquals(2, recCalls)

        // Local follow + watch history
        val detail = LiveRoomDetail(roomId = "1002", title = "房间B", anchorName = "主播B", status = LiveRoomStatus.LIVE)
        assertTrue(repo.toggleLocalFollow(detail))
        assertTrue(repo.isAnchorFollowed("1002"))
        repo.recordWatchHistory(detail)
        assertEquals(1, repo.watchHistory.value.size)
        assertEquals("1002", repo.watchHistory.value.first().roomId)

        // Unfollow cleanly
        assertFalse(repo.toggleLocalFollow(detail))
        assertFalse(repo.isAnchorFollowed("1002"))
    }

    private fun zlibCompress(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }
}
