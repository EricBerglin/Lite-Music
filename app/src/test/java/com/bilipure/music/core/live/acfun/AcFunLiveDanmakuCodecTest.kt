package com.bilipure.music.core.live.acfun

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class AcFunLiveDanmakuCodecTest {

    @Test
    fun `AES-CBC encrypt and decrypt round-trips cleanly`() {
        val key = ByteArray(16) { (it + 1).toByte() }
        val plain = "Hello AcFun KLink Protobuf!".toByteArray(Charsets.UTF_8)
        val cipher = AcFunLiveDanmakuClient.encryptAesCbc(plain, key)
        val decrypted = AcFunLiveDanmakuClient.decryptAesCbc(cipher, key)
        assertNotNull(decrypted)
        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun `decodeZtLiveScMessage parses raw and GZIP CommonActionSignalComment`() {
        val userInfo = ProtoWriter().apply {
            writeString(2, "初音的葱油饼")
        }.toByteArray()
        val comment = ProtoWriter().apply {
            writeString(1, "AC娘报道！这首高音太稳了")
            writeBytes(3, userInfo)
        }.toByteArray()
        val signalItem = ProtoWriter().apply {
            writeString(1, "CommonActionSignalComment")
            writeBytes(2, comment)
        }.toByteArray()
        val actionSignal = ProtoWriter().apply {
            writeBytes(1, signalItem)
        }.toByteArray()

        // 1. Raw (compressionType = 1)
        val rawSc = ProtoWriter().apply {
            writeString(1, "ZtLiveScActionSignal")
            writeVarint(2, 1L)
            writeBytes(3, actionSignal)
        }.toByteArray()

        var seq = 1L
        val rawMsgs = AcFunLiveDanmakuClient.decodeZtLiveScMessage(rawSc) { seq++ }
        assertEquals(1, rawMsgs.size)
        assertEquals("初音的葱油饼", rawMsgs[0].userName)
        assertEquals("AC娘报道！这首高音太稳了", rawMsgs[0].text)

        // 2. GZIP compressed (compressionType = 2)
        val gzipped = ByteArrayOutputStream().use { bos ->
            GZIPOutputStream(bos).use { it.write(actionSignal) }
            bos.toByteArray()
        }
        val gzSc = ProtoWriter().apply {
            writeString(1, "ZtLiveScActionSignal")
            writeVarint(2, 2L)
            writeBytes(3, gzipped)
        }.toByteArray()

        val gzMsgs = AcFunLiveDanmakuClient.decodeZtLiveScMessage(gzSc) { seq++ }
        assertEquals(1, gzMsgs.size)
        assertEquals("初音的葱油饼", gzMsgs[0].userName)
        assertEquals("AC娘报道！这首高音太稳了", gzMsgs[0].text)
    }
}
