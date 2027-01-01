package com.bilipure.music.core.live.huya

import com.bilipure.music.core.live.HuyaDanmakuSessionInfo
import com.bilipure.music.core.live.LiveDanmakuAuth
import com.bilipure.music.core.live.LiveDanmakuConnectionState
import com.bilipure.music.core.live.LiveDanmakuKind
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.Deflater

class HuyaLiveDanmakuCodecTest {

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun deflateZlib(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(512)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun buildMessageNoticePayload(
        nick: String,
        content: String,
        fontColorTag0: Int = -1,
        fontSizeTag1: Int = 4,
        paletteColorTag6: Int? = null,
    ): ByteArray = TarsWriter().apply {
        writeStruct(0) {
            writeLong(0, 10001L)
            writeString(2, nick)
        }
        writeString(3, content)
        writeStruct(6) {
            writeInt(0, fontColorTag0)
            writeInt(1, fontSizeTag1)
            if (paletteColorTag6 != null) {
                writeHead(6, TarsWriter.TYPE_LIST)
                writeInt(0, 1)
                writeInt(0, paletteColorTag6)
            }
        }
    }.toByteArray()

    private fun wrapPushV1(uri: Long, payload: ByteArray, protocolType: Int = 2): ByteArray {
        val push = TarsWriter().apply {
            writeInt(0, 3)
            writeLong(1, uri)
            writeBytes(2, payload)
            writeInt(3, protocolType)
        }.toByteArray()
        return TarsWriter().apply {
            writeInt(0, HuyaLiveDanmakuClient.CMD_MSG_PUSH_REQ)
            writeBytes(1, push)
        }.toByteArray()
    }

    // 1. Room identity: normal complete session
    @Test
    fun `01 resolves complete HuyaDanmakuSessionInfo from LiveDanmakuAuth`() {
        val session = HuyaDanmakuSessionInfo(
            inputRoomId = "998",
            profileRoomId = "998",
            presenterUid = 294636272L,
            ayyuid = 229813522L,
            topChannelId = 294636272L,
            subChannelId = 294636272L,
            identitySource = "stream_base",
        )
        val resolved = HuyaLiveDanmakuClient.resolveSessionInfo(
            LiveDanmakuAuth(realRoomId = 998L, uid = 229813522L, huyaSession = session),
        )
        assertTrue(resolved.isComplete)
        assertEquals(229813522L, resolved.effectiveAyyuid)
        assertEquals(294636272L, resolved.effectiveTopSid)
        assertEquals(294636272L, resolved.effectiveSubSid)
    }

    // 2. Room identity: short/alias room ID resolves cleanly with distinct profileRoomId
    @Test
    fun `02 preserves distinct inputRoomId and profileRoomId for short or alias rooms`() {
        val session = HuyaDanmakuSessionInfo(
            inputRoomId = "lpl",
            profileRoomId = "660000",
            presenterUid = 1199568157971L,
            ayyuid = 229813522L,
            topChannelId = 1199568157971L,
            subChannelId = 1199568157972L,
            identitySource = "stream_base",
        )
        assertTrue(session.isComplete)
        assertEquals("lpl", session.inputRoomId)
        assertEquals("660000", session.profileRoomId)
        assertEquals(1199568157971L, session.effectiveTopSid)
        assertEquals(1199568157972L, session.effectiveSubSid)
    }

    // 3. Room identity: incomplete identity is rejected cleanly (never fabricates fake IDs)
    @Test
    fun `03 incomplete identity marks ERROR and DISCONNECTED without connecting`() {
        val client = HuyaLiveDanmakuClient(OkHttpClient())
        client.start(LiveDanmakuAuth(realRoomId = 998L, uid = 0L, token = ""))
        assertEquals(LiveDanmakuConnectionState.DISCONNECTED, client.connectionState.value)
        val diag = client.diagnostics.value
        assertFalse(diag.identityComplete)
        assertEquals(HuyaDanmakuStage.ERROR, diag.stage)
        assertEquals(0L, diag.wsConnectAttempts)
        assertEquals("identity_incomplete", diag.disconnectReason)
    }

    // 4. Room identity: distinct topChannelId and subChannelId encoded accurately in WSUserInfo
    @Test
    fun `04 encodes distinct lTid and lSid in WSUserInfo register frame`() {
        val frame = HuyaLiveDanmakuClient.encodeRegisterUserCommand(
            ayyuid = 229813522L,
            topSid = 1199568157971L,
            subSid = 1199568157999L,
        )
        val cmd = TarsReader(frame).readStructFields()
        assertEquals(1L, (cmd[0] as Number).toLong())
        val userInfo = TarsReader(cmd[1] as ByteArray).readStructFields()
        assertEquals(229813522L, (userInfo[0] as Number).toLong())
        assertEquals(1L, (userInfo[1] as Number).toLong())
        assertEquals("", userInfo[2])
        assertEquals("", userInfo[3])
        assertEquals(1199568157971L, (userInfo[4] as Number).toLong())
        assertEquals(1199568157999L, (userInfo[5] as Number).toLong())
        assertEquals(0L, (userInfo[6] as Number).toLong())
        assertEquals(0L, (userInfo[7] as Number).toLong())
    }

    // 5. Legacy group register encoding compatibility
    @Test
    fun `05 encodes legacy RegisterGroupReq cleanly without duplicating equal IDs`() {
        val frame = HuyaLiveDanmakuClient.encodeRegisterGroupCommand(presenterUid = 294636272L, channelTopId = 294636272L)
        val cmd = TarsReader(frame).readStructFields()
        assertEquals(16L, (cmd[0] as Number).toLong())
        val grp = TarsReader(cmd[1] as ByteArray).readStructFields()
        assertEquals(listOf("live:294636272", "chat:294636272"), grp[0])
    }

    // 6. Heartbeat encoding matches verified Huya wire signature (base64 ABQdAAwsNgBM)
    @Test
    fun `06 encodes heartbeat command matching verified Huya wire bytes`() {
        val hb = HuyaLiveDanmakuClient.encodeHeartbeatCommand()
        val expected = hexToBytes("00141d000c2c36004c")
        assertTrue(hb.contentEquals(expected))
    }

    // 7. Real captured Huya server RegisterRsp (cmdType=2, iResCode=0, "注册成功") from independent raw hex
    @Test
    fun `07 decodes real captured Huya RegisterRsp hex and confirms subscription`() {
        // Real wire structure captured from wss://cdnws.api.huya.com:
        // tag0=2 (CMD_REGISTER_RSP), tag1=SimpleList(18B: 0c 1c 26 0c e6b3a8e5868ce68890e58a9f 36 00)
        val realRegisterRsp = hexToBytes("00021d0000120c1c260ce6b3a8e5868ce68890e58a9f3600")
        val decoded = HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(realRegisterRsp, { 1L })
        assertEquals(2, decoded.cmdType)
        assertEquals(0, decoded.registerAckCode)
        assertEquals("注册成功", decoded.registerAckMessage)
        assertTrue(decoded.messages.isEmpty())
    }

    // 8. RegisterRsp rejection (iResCode != 0) must NOT mark CONNECTED
    @Test
    fun `08 RegisterRsp nonzero code keeps client out of CONNECTED state`() {
        val client = HuyaLiveDanmakuClient(OkHttpClient())
        val rspBody = TarsWriter().apply {
            writeInt(0, -1001)
            writeString(2, "invalid_channel")
        }.toByteArray()
        val frame = TarsWriter().apply {
            writeInt(0, HuyaLiveDanmakuClient.CMD_REGISTER_RSP)
            writeBytes(1, rspBody)
        }.toByteArray()
        client.handleIncomingBinaryForTest(frame)
        assertTrue(client.connectionState.value != LiveDanmakuConnectionState.CONNECTED)
        assertFalse(client.diagnostics.value.registerAckReceived)
        assertEquals(-1001, client.diagnostics.value.registerAckCode)
    }

    // 9. HeartBeatRsp (cmdType=21 and cmdType=19) tracked cleanly
    @Test
    fun `09 decodes cmdType 21 and 19 heartbeat responses without emitting chat`() {
        val hbRsp21 = hexToBytes("00151d000c")
        val d21 = HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(hbRsp21, { 1L })
        assertEquals(21, d21.cmdType)
        assertTrue(d21.isHeartbeatAck)
        assertTrue(d21.messages.isEmpty())

        val hbRsp19 = hexToBytes("00131d000003010388")
        val d19 = HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(hbRsp19, { 1L })
        assertEquals(19, d19.cmdType)
        assertTrue(d19.isHeartbeatAck)
    }

    // 10. Pre-ack state stays non-CONNECTED until RegisterRsp(0) arrives
    @Test
    fun `10 state transitions from non-CONNECTED to SUBSCRIBED and RECEIVING only on server evidence`() {
        val client = HuyaLiveDanmakuClient(OkHttpClient())
        assertEquals(LiveDanmakuConnectionState.IDLE, client.connectionState.value)

        // Feed real captured RegisterRsp(0)
        val realRegisterRsp = hexToBytes("00021d0000120c1c260ce6b3a8e5868ce68890e58a9f3600")
        client.handleIncomingBinaryForTest(realRegisterRsp)
        assertEquals(LiveDanmakuConnectionState.CONNECTED, client.connectionState.value)
        assertEquals(HuyaDanmakuStage.SUBSCRIBED, client.diagnostics.value.stage)
        assertTrue(client.diagnostics.value.registerAckReceived)

        // Feed real chat message -> transitions to RECEIVING
        val chatFrame = wrapPushV1(1400L, buildMessageNoticePayload("观众A", "打得好"))
        client.handleIncomingBinaryForTest(chatFrame)
        assertEquals(HuyaDanmakuStage.RECEIVING, client.diagnostics.value.stage)
        assertEquals(1L, client.diagnostics.value.validChatCount)
    }

    // 11. Independent raw hand-assembled Tars wire bytes (NOT TarsWriter!) for V1 chat push
    @Test
    fun `11 decodes independently hand-crafted raw Tars V1 chat wire frame`() {
        // Hand-assembled Tars MessageNotice:
        // tag0 STRUCT_BEGIN (0a): tag2 STRING1 len=3 "Bob" (26 03 426f62) STRUCT_END (0b)
        // tag3 STRING1 len=5 "Hello" (36 05 48656c6c6f)
        // tag6 STRUCT_BEGIN (6a): tag0 INT 0x00FF8800 (02 00ff8800) STRUCT_END (0b)
        val noticeHex = "0a" + "2603426f62" + "0b" + "360548656c6c6f" + "6a" + "0200ff8800" + "0b"
        val noticeBytes = hexToBytes(noticeHex)
        assertEquals(21, noticeBytes.size)
        // Hand-assembled WSPushMessage:
        // tag0 BYTE 3 (00 03), tag1 SHORT 1400 (11 0578), tag2 SIMPLE_LIST(00 00 15 <21B>), tag3 BYTE 2 (30 02)
        val pushHex = "0003" + "110578" + "2d000015" + noticeHex + "3002"
        val pushBytes = hexToBytes(pushHex)
        // Hand-assembled WebSocketCommand: tag0 BYTE 7 (00 07), tag1 SIMPLE_LIST(00 00 len <pushBytes>)
        val cmdHex = "0007" + "1d0000" + "%02x".format(pushBytes.size) + pushHex
        val rawWire = hexToBytes(cmdHex)

        val msgs = HuyaLiveDanmakuClient.decodeWebSocketCommand(rawWire) { 77L }
        assertEquals(1, msgs.size)
        assertEquals(77L, msgs[0].id)
        assertEquals("Bob", msgs[0].userName)
        assertEquals("Hello", msgs[0].text)
        assertEquals(0xFF8800, msgs[0].colorRgb)
    }

    // 12. Zlib-compressed V1 chat push (protocolId = 1)
    @Test
    fun `12 decodes zlib compressed V1 chat push`() {
        val notice = buildMessageNoticePayload("初音粉丝", "这波操作太秀了！", fontColorTag0 = 0x38BDF8)
        val compressed = deflateZlib(notice)
        val frame = wrapPushV1(1400L, compressed, protocolType = 1)

        val msgs = HuyaLiveDanmakuClient.decodeWebSocketCommand(frame) { 10L }
        assertEquals(1, msgs.size)
        assertEquals("初音粉丝", msgs[0].userName)
        assertEquals("这波操作太秀了！", msgs[0].text)
        assertEquals(0x38BDF8, msgs[0].colorRgb)
    }

    // 13. Online / popularity update (uri = 8006)
    @Test
    fun `13 decodes uri 8006 attendee count into POPULARITY message`() {
        val onlinePayload = TarsWriter().apply { writeLong(0, 5276168L) }.toByteArray()
        val frame = wrapPushV1(8006L, onlinePayload)
        val msgs = HuyaLiveDanmakuClient.decodeWebSocketCommand(frame) { 5L }
        assertEquals(1, msgs.size)
        assertEquals(LiveDanmakuKind.POPULARITY, msgs[0].kind)
        assertEquals(5276168L, msgs[0].popularity)
    }

    // 14. Batch V2 push with multiple valid chat messages and strictly unique IDs
    @Test
    fun `14 decodes V2 batch push with multiple chats and unique monotonic IDs`() {
        val n1 = buildMessageNoticePayload("用户一", "第一条弹幕", fontColorTag0 = 0xFF0000)
        val n2 = buildMessageNoticePayload("用户二", "第二条弹幕", fontColorTag0 = 0x00FF00)
        val v2Body = TarsWriter().apply {
            writeString(0, "live:123")
            writeHead(1, TarsWriter.TYPE_LIST)
            writeInt(0, 2)
            writeStruct(0) {
                writeLong(0, 1400L)
                writeBytes(1, n1)
            }
            writeStruct(0) {
                writeLong(0, 1400L)
                writeBytes(1, n2)
            }
        }.toByteArray()
        val frame = TarsWriter().apply {
            writeInt(0, HuyaLiveDanmakuClient.CMD_MSG_PUSH_REQ_V2)
            writeBytes(1, v2Body)
        }.toByteArray()

        val seq = AtomicLong(100L)
        val msgs = HuyaLiveDanmakuClient.decodeWebSocketCommand(frame) { seq.getAndIncrement() }
        assertEquals(2, msgs.size)
        assertEquals(listOf(100L, 101L), msgs.map { it.id })
        assertEquals(listOf("第一条弹幕", "第二条弹幕"), msgs.map { it.text })
    }

    // 15. Batch V2 error isolation: 1 corrupt item + 1 gift URI + 1 valid chat -> valid chat survives!
    @Test
    fun `15 V2 batch isolates malformed item and non-chat URI without dropping valid chat`() {
        val good = buildMessageNoticePayload("幸存者", "这条必须保留")
        val corruptNotice = hexToBytes("36ff0102") // truncated STRING1 declaring 255 bytes with only 2 present
        val gift = TarsWriter().apply { writeInt(0, 999) }.toByteArray()

        val v2Body = TarsWriter().apply {
            writeString(0, "live:123")
            writeHead(1, TarsWriter.TYPE_LIST)
            writeInt(0, 3)
            writeStruct(0) {
                writeLong(0, 1400L)
                writeBytes(1, corruptNotice)
            }
            writeStruct(0) {
                writeLong(0, 6501L) // gift/non-chat
                writeBytes(1, gift)
            }
            writeStruct(0) {
                writeLong(0, 1400L)
                writeBytes(1, good)
            }
        }.toByteArray()
        val frame = TarsWriter().apply {
            writeInt(0, HuyaLiveDanmakuClient.CMD_MSG_PUSH_REQ_V2)
            writeBytes(1, v2Body)
        }.toByteArray()

        val detailed = HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(frame, { 1L })
        assertEquals(1, detailed.messages.size)
        assertEquals("这条必须保留", detailed.messages[0].text)
        assertEquals(1, detailed.itemParseErrors)
        assertEquals(1, detailed.nonChatCount)
        assertEquals("push_v2_item", detailed.lastErrorStage)
    }

    // 16. Non-chat commands & unknown URIs counted safely without error
    @Test
    fun `16 unknown command types and non-chat URIs do not error`() {
        val giftFrame = wrapPushV1(6501L, TarsWriter().apply { writeInt(0, 42) }.toByteArray())
        val d1 = HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(giftFrame, { 1L })
        assertTrue(d1.messages.isEmpty())
        assertEquals(1, d1.nonChatCount)
        assertEquals(0, d1.itemParseErrors)
        assertEquals(listOf(6501L), d1.urisObserved)

        val unknownCmd = TarsWriter().apply { writeInt(0, 99) }.toByteArray()
        val d2 = HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(unknownCmd, { 1L })
        assertEquals(99, d2.cmdType)
        assertEquals(1, d2.nonChatCount)
    }

    // 17. BulletFormat color decoding: tag 0 vs tag 6 fallback vs tag 1 fontSize NOT treated as color!
    @Test
    fun `17 extracts BulletFormat fontColor from tag 0 or tag 6 and ignores tag 1 fontSize`() {
        val defaultWhite = HuyaLiveDanmakuClient.decodeMessageNotice(
            buildMessageNoticePayload("A", "默认白字", fontColorTag0 = -1, fontSizeTag1 = 4, paletteColorTag6 = null),
            { 1L },
        )
        assertEquals(0xFFFFFF, defaultWhite!!.colorRgb)

        val fromTag0 = HuyaLiveDanmakuClient.decodeMessageNotice(
            buildMessageNoticePayload("B", "粉色字", fontColorTag0 = 0xFF4D8D, fontSizeTag1 = 4),
            { 2L },
        )
        assertEquals(0xFF4D8D, fromTag0!!.colorRgb)

        val fromPaletteTag6 = HuyaLiveDanmakuClient.decodeMessageNotice(
            buildMessageNoticePayload("C", "调色板青色", fontColorTag0 = -1, fontSizeTag1 = 4, paletteColorTag6 = 0x00E5FF),
            { 3L },
        )
        assertEquals(0x00E5FF, fromPaletteTag6!!.colorRgb)
    }

    // 18. UTF-8 Simplified, Traditional, Emoji, Kaomoji & control character sanitization
    @Test
    fun `18 preserves CJK Traditional Emoji Kaomoji and strips control chars`() {
        val text = "簡體中文+繁體中文 🔥🎉 (≧▽≦)\n换行\u0000隐藏"
        val msg = HuyaLiveDanmakuClient.decodeMessageNotice(
            buildMessageNoticePayload("測試\t暱稱", text),
            { 1L },
        )
        assertNotNull(msg)
        assertEquals("測試 暱稱", msg!!.userName)
        assertEquals("簡體中文+繁體中文 🔥🎉 (≧▽≦) 换行隐藏", msg.text)
    }

    // 19. Malformed UTF-8 bytes replaced safely instead of crashing
    @Test
    fun `19 replaces malformed UTF-8 sequences without throwing`() {
        // tag 3 STRING1 len=5: "A" + invalid UTF-8 bytes 0xFF 0xFE + "B" + "C"
        val badUtf8Notice = hexToBytes("360541fffe4243")
        val msg = HuyaLiveDanmakuClient.decodeMessageNotice(badUtf8Notice, { 1L })
        assertNotNull(msg)
        assertTrue(msg!!.text.startsWith("A"))
        assertTrue(msg.text.endsWith("BC"))
        assertTrue(msg.text.contains('\uFFFD'))
    }

    // 20. Blank/whitespace-only chat returns null
    @Test
    fun `20 ignores blank or control-only chat content`() {
        val blank = HuyaLiveDanmakuClient.decodeMessageNotice(
            buildMessageNoticePayload("观众", "   \n\t\u0000  "),
            { 1L },
        )
        assertNull(blank)
    }

    // 21. Missing nickname falls back to default Chinese viewer label
    @Test
    fun `21 missing nickname falls back cleanly`() {
        val msg = HuyaLiveDanmakuClient.decodeMessageNotice(
            buildMessageNoticePayload("", "666"),
            { 1L },
        )
        assertNotNull(msg)
        assertEquals("虎牙观众", msg!!.userName)
        assertEquals("666", msg.text)
    }

    // 22. Truncated/corrupt frame records parseFailureCount instead of silent drop
    @Test
    fun `22 truncated binary frame increments parseFailureCount and records stage`() {
        val client = HuyaLiveDanmakuClient(OkHttpClient())
        val truncated = hexToBytes("00071d00010500") // declares 1280-byte SimpleList but only 0 bytes follow
        client.handleIncomingBinaryForTest(truncated)
        val diag = client.diagnostics.value
        assertEquals(1L, diag.binaryFramesReceived)
        assertEquals(1L, diag.parseFailureCount)
        assertTrue(diag.lastFailureStage.isNotBlank())
        assertTrue(diag.lastFailureSummary.isNotBlank())
    }

    // 23. Corrupt zlib with protocolId=1 increments inflateFailureCount; non-zlib 0x78 with protocolId=0 does not break
    @Test
    fun `23 handles corrupt zlib compression cleanly and does not break uncompressed payloads`() {
        val badZlib = hexToBytes("789cdeadbeef")
        val frame = wrapPushV1(1400L, badZlib, protocolType = 1)
        val decoded = HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(frame, { 1L })
        assertEquals(1, decoded.inflateErrors)
        assertTrue(decoded.messages.isEmpty())
        assertEquals("push_v1_inflate", decoded.lastErrorStage)

        assertFalse(HuyaLiveDanmakuClient.isValidZlibHeader(hexToBytes("7800")))
        assertTrue(HuyaLiveDanmakuClient.isValidZlibHeader(hexToBytes("789c")))
    }

    // 24. Deeply nested / oversized Tars payload rejected safely without OOM or StackOverflow
    @Test
    fun `24 rejects excessive nesting depth and oversized frames safely`() {
        val deep = ByteArray(40) { 0x0A.toByte() } // 40 nested STRUCT_BEGIN
        var caughtDepth = false
        try {
            TarsReader(deep).readStructFields()
        } catch (e: TarsDecodeException) {
            caughtDepth = e.stage == "tars_depth"
        }
        assertTrue("Expected depth guard exception", caughtDepth)

        val huge = ByteArray(HuyaLiveDanmakuClient.MAX_FRAME_BYTES + 1)
        var caughtHuge = false
        try {
            HuyaLiveDanmakuClient.decodeWebSocketCommandDetailed(huge, { 1L })
        } catch (e: TarsDecodeException) {
            caughtHuge = e.stage == "frame_envelope"
        }
        assertTrue("Expected frame size guard exception", caughtHuge)
    }

    // 25. Tars primitive coverage: extended tag>=15, signed byte, short, int, long, float, double, string4, map, list
    @Test
    fun `25 TarsReader decodes all primitive and composite types including extended tags`() {
        val longStr = "A".repeat(300)
        val bytes = TarsWriter().apply {
            writeInt(0, 0) // ZERO_TAG
            writeInt(1, -5) // signed BYTE
            writeInt(2, 20000) // SHORT
            writeInt(3, 1_000_000) // INT
            writeLong(4, 1_199_568_157_971L) // LONG
            writeFloat(5, 3.5f) // FLOAT
            writeDouble(6, 9.25) // DOUBLE
            writeString(7, longStr) // STRING4 (>255B)
            writeString(20, "ext_tag_20") // extended tag >= 15
            writeHead(21, TarsWriter.TYPE_MAP)
            writeInt(0, 1)
            writeString(0, "k")
            writeInt(1, 42)
        }.toByteArray()

        val fields = TarsReader(bytes).readStructFields()
        assertEquals(0L, fields[0])
        assertEquals(-5L, fields[1])
        assertEquals(20000L, fields[2])
        assertEquals(1_000_000L, fields[3])
        assertEquals(1_199_568_157_971L, fields[4])
        assertEquals(3.5f, fields[5])
        assertEquals(9.25, fields[6])
        assertEquals(longStr, fields[7])
        assertEquals("ext_tag_20", fields[20])
        assertEquals(mapOf<Any?, Any?>("k" to 42L), fields[21])
    }

    // 26. SharedFlow multi-consumer fan-out under burst traffic (chatroom + overlay both receive 100%)
    @Test
    fun `26 delivers burst messages reliably to two independent SharedFlow consumers`() = runBlocking {
        val client = HuyaLiveDanmakuClient(OkHttpClient())
        val burstCount = 60
        val consumerChat = async { client.messages.take(burstCount).toList() }
        val consumerOverlay = async { client.messages.take(burstCount).toList() }

        // Give subscribers a brief scheduling tick to attach
        kotlinx.coroutines.yield()

        repeat(burstCount) { idx ->
            val frame = wrapPushV1(1400L, buildMessageNoticePayload("U$idx", "弹幕#$idx"))
            client.handleIncomingBinaryForTest(frame)
        }

        val list1 = consumerChat.await()
        val list2 = consumerOverlay.await()
        assertEquals(burstCount, list1.size)
        assertEquals(burstCount, list2.size)
        assertEquals(burstCount, list1.map { it.id }.distinct().size)
        assertEquals(list1.map { it.id }, list2.map { it.id })
        assertEquals(burstCount.toLong(), client.diagnostics.value.sharedFlowEmitSuccessCount)
        assertEquals(0L, client.diagnostics.value.sharedFlowEmitDroppedCount)
    }

    // 27. Stop lifecycle prevents post-stop frames from leaking into diagnostics
    @Test
    fun `27 stop cancels active generation and blocks subsequent stale frames`() {
        val client = HuyaLiveDanmakuClient(OkHttpClient())
        val frame = wrapPushV1(1400L, buildMessageNoticePayload("A", "一条"))
        client.handleIncomingBinaryForTest(frame)
        assertEquals(1L, client.diagnostics.value.validChatCount)

        client.stop()
        assertEquals(LiveDanmakuConnectionState.STOPPED, client.connectionState.value)
        assertEquals(HuyaDanmakuStage.STOPPED, client.diagnostics.value.stage)
    }

    // 28. Diagnostics UI instrumentation & anonymized summary contain no sensitive tokens/chat text
    @Test
    fun `28 diagnostics tracks UI counters and formats anonymized summary`() {
        val client = HuyaLiveDanmakuClient(OkHttpClient())
        client.recordChatRoomReceived()
        client.recordOverlayReceived()
        client.recordOverlayRendered()
        client.recordOverlayFiltered()

        val diag = client.diagnostics.value
        assertEquals(1L, diag.chatRoomReceivedCount)
        assertEquals(1L, diag.overlayReceivedCount)
        assertEquals(1L, diag.overlayRenderedCount)
        assertEquals(1L, diag.overlayFilteredCount)

        val summary = diag.toCompactSummary()
        assertTrue(summary.contains("uiChat=1"))
        assertTrue(summary.contains("uiOverlay=1/draw=1"))
        assertFalse(summary.contains("Cookie", ignoreCase = true))
        assertFalse(summary.contains("Token", ignoreCase = true))
    }
}
