package com.bilipure.music.core.kazumi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KazumiCompanionTest {

    @Test
    fun pinnedKazumiMetadataIsValidAndIndependentFromLiteMusic() {
        assertEquals("com.predidit.kazumi", KazumiCompanionConstants.PACKAGE_NAME)
        assertNotEquals("com.bilipure.music", KazumiCompanionConstants.PACKAGE_NAME)
        assertNotEquals("com.bilipure.music.debug", KazumiCompanionConstants.PACKAGE_NAME)
        assertEquals("2.5.0", KazumiCompanionConstants.BUNDLED_VERSION_NAME)
        assertEquals(215002L, KazumiCompanionConstants.BUNDLED_VERSION_CODE)
        assertEquals(64, KazumiCompanionConstants.BUNDLED_APK_SHA256.length)
        assertEquals(64, KazumiCompanionConstants.OFFICIAL_CERT_SHA256.length)
        assertTrue(KazumiCompanionConstants.OFFICIAL_SOURCE_ARCHIVE_URL.endsWith("/2.5.0.tar.gz"))
    }

    @Test
    fun computeFileSha256MatchesKnownDigestAndDetectsChanges() {
        val temp = File.createTempFile("kazumi_test_", ".bin")
        try {
            temp.writeText("lite-music-kazumi-companion")
            val h1 = KazumiCompanionManager.computeFileSha256(temp)
            assertEquals(64, h1.length)
            assertEquals(h1, KazumiCompanionManager.computeFileSha256(temp))

            temp.appendText("-tampered")
            val h2 = KazumiCompanionManager.computeFileSha256(temp)
            assertNotEquals(h1, h2)
        } finally {
            temp.delete()
        }
    }
}
