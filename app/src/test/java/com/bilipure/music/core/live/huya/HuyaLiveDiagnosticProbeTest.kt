package com.bilipure.music.core.live.huya

import com.bilipure.music.core.live.LiveDanmakuKind
import com.bilipure.music.core.live.LiveRoom
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume
import org.junit.Test
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Authoritative Local JVM 5-Room 65-Second Live Integration Verification.
 * Directly invokes production [HuyaLiveProvider] and [HuyaLiveDanmakuClient] without Android UI.
 * Guarded by HUYA_LIVE_PROBE=true so offline CI unit tests stay fast & deterministic.
 * Prints ONLY anonymized statistics & timestamps (NEVER logs raw chat text, usernames, or cookies).
 */
class HuyaLiveDiagnosticProbeTest {

    private data class RoomVerificationResult(
        val categoryLabel: String,
        val inputRoomId: String,
        val resolvedRoomId: String,
        val area: String,
        val popularity: Long,
        val playLinesCount: Int,
        val diag: HuyaDanmakuDiagnostics,
        val chatRoomConsumerCount: Int,
        val overlayConsumerCount: Int,
        val chatArrivalOffsetsSec: List<Long>,
    )

    @Test
    fun verifyFiveLiveHuyaRooms65Seconds(): Unit = runBlocking {
        Assume.assumeTrue(
            "Set HUYA_LIVE_PROBE=true to run 5-room live verification",
            System.getenv("HUYA_LIVE_PROBE") == "true" || System.getProperty("huya.live.probe") == "true",
        )

        val http = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        val provider = HuyaLiveProvider(http)

        val recPage1 = provider.getRecommendedRooms(page = 1).rooms
        val lolRooms = runCatching { provider.getCategoryRooms("1", "1", page = 1).rooms }.getOrDefault(emptyList())
        val entRooms = runCatching { provider.getCategoryRooms("8", "2135", page = 1).rooms }.getOrDefault(emptyList())
        val recPage3 = runCatching { provider.getRecommendedRooms(page = 3).rooms }.getOrDefault(emptyList())

        val usedIds = HashSet<String>()
        fun pickUnique(candidates: List<LiveRoom>): LiveRoom? =
            candidates.firstOrNull { it.roomId.isNotBlank() && usedIds.add(it.roomId) }

        val highGame = pickUnique(lolRooms.sortedByDescending { it.popularity })
            ?: pickUnique(recPage1.sortedByDescending { it.popularity })
            ?: error("No high-traffic gaming room")
        val highEnt = pickUnique(entRooms.sortedByDescending { it.popularity })
            ?: pickUnique(recPage1.filter { it.areaName.contains("户外") || it.areaName.contains("星秀") || it.areaName.contains("一起看") }.sortedByDescending { it.popularity })
            ?: pickUnique(recPage1.sortedByDescending { it.popularity })
            ?: error("No high-traffic entertainment room")
        val midRoom = pickUnique(recPage1.drop(recPage1.size / 3))
            ?: pickUnique(recPage1)
            ?: error("No medium-traffic room")
        val lowRoom = pickUnique(recPage3.sortedBy { it.popularity })
            ?: pickUnique(recPage1.sortedBy { it.popularity })
            ?: error("No low-traffic room")
        val shortIdRoom = pickUnique(recPage1.filter { it.roomId.length <= 5 }.sortedByDescending { it.popularity })
            ?: pickUnique(recPage1.sortedByDescending { it.popularity })
            ?: error("No short-ID room")

        val targets = listOf(
            "1.高人气游戏" to highGame,
            "2.高人气娱乐" to highEnt,
            "3.中人气房间" to midRoom,
            "4.低人气房间" to lowRoom,
            "5.短号房间" to shortIdRoom,
        )

        println("=== Running 65s live verification across 5 real Huya rooms (production HuyaLiveProvider + HuyaLiveDanmakuClient) ===")
        val results = coroutineScope {
            targets.map { (label, room) ->
                async {
                    val detail = provider.getRoomDetail(room.roomId)
                    val playLines = runCatching { provider.getPlayInfo(detail.roomId).lines.size }.getOrDefault(-1)
                    val client = HuyaLiveDanmakuClient(httpClient = http)
                    val chatRoomCount = AtomicInteger(0)
                    val overlayCount = AtomicInteger(0)
                    val chatOffsets = Collections.synchronizedList(mutableListOf<Long>())
                    val startMs = System.currentTimeMillis()

                    val c1 = launch {
                        client.messages.collect { msg ->
                            if (msg.kind == LiveDanmakuKind.CHAT) {
                                client.recordChatRoomReceived()
                                chatRoomCount.incrementAndGet()
                                if (chatOffsets.size < 15) {
                                    chatOffsets += (System.currentTimeMillis() - startMs) / 1000L
                                }
                            }
                        }
                    }
                    val c2 = launch {
                        client.messages.collect { msg ->
                            if (msg.kind == LiveDanmakuKind.CHAT) {
                                client.recordOverlayReceived()
                                overlayCount.incrementAndGet()
                            }
                        }
                    }

                    detail.danmakuAuth?.let { client.start(it) }
                    delay(65_000L)
                    val snapshot = client.diagnostics.value
                    client.stop()
                    c1.cancel()
                    c2.cancel()

                    RoomVerificationResult(
                        categoryLabel = label,
                        inputRoomId = room.roomId,
                        resolvedRoomId = detail.roomId,
                        area = detail.areaName.ifBlank { room.areaName },
                        popularity = detail.popularity.takeIf { it > 0L } ?: room.popularity,
                        playLinesCount = playLines,
                        diag = snapshot,
                        chatRoomConsumerCount = chatRoomCount.get(),
                        overlayConsumerCount = overlayCount.get(),
                        chatArrivalOffsetsSec = chatOffsets.toList(),
                    )
                }
            }.awaitAll()
        }

        println("=== FINAL 65s LIVE HUYA VERIFICATION TABLE (ANONYMIZED) ===")
        for (r in results) {
            val d = r.diag
            println(
                "LIVE_ROW | ${r.categoryLabel} | in=${r.inputRoomId}->real=${r.resolvedRoomId} | area=${r.area} | pop=${r.popularity} | " +
                    "playLines=${r.playLinesCount} | idOk=${d.identityComplete}(${d.roomIdentityType},top=${d.topChannelId},sub=${d.subChannelId}) | " +
                    "wsOpen=${d.wsOpenCount} | stage=${d.stage} | pub=${d.publicState} | subSend=${d.registerSendOk} | " +
                    "subAck=${d.registerAckReceived}(code=${d.registerAckCode}) | hb=${d.heartbeatSentCount}/${d.heartbeatAckCount} | " +
                    "binFrames=${d.binaryFramesReceived} | chats=${d.validChatCount} | online=${d.popularityUpdateCount} | " +
                    "nonChat=${d.nonChatFrameCount} | parseErr=${d.parseFailureCount} | inflateErr=${d.inflateFailureCount} | " +
                    "flowEmit=${d.sharedFlowEmitSuccessCount}(drop=${d.sharedFlowEmitDroppedCount}) | " +
                    "chatRoomRx=${r.chatRoomConsumerCount} | overlayRx=${r.overlayConsumerCount} | reconn=${d.reconnectAttempts} | " +
                    "chatSec=${r.chatArrivalOffsetsSec} | cmds=${d.cmdTypeCounts} | uris=${d.uriCounts}",
            )
        }
        Unit
    }
}
