package com.bilipure.music.core.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BiliCreatorPoolTest {

    @Before
    fun resetPool() {
        BiliCreatorPool.clearForTest()
    }

    @Test
    fun harvestDeduplicatesRespectsCapAndRotatesWithoutImmediateRepeats() {
        val harvestedIds = (100001L..100300L).toList()
        BiliCreatorPool.harvest(harvestedIds, tag = "video")
        BiliCreatorPool.harvest(listOf(100001L, 100002L, -5L, 0L), tag = "dup")

        assertEquals(240, BiliCreatorPool.harvestedCount())

        val preferred = listOf(888881L, 888882L, 888883L, 888884L)
        val batch1 = BiliCreatorPool.pickRotatingBatch(preferredMids = preferred, batchSize = 5, page = 1)
        val batch2 = BiliCreatorPool.pickRotatingBatch(preferredMids = preferred, batchSize = 5, page = 2)

        assertEquals(5, batch1.size)
        assertEquals(5, batch2.size)
        assertEquals(batch1.size, batch1.distinct().size)
        assertEquals(batch2.size, batch2.distinct().size)
        // Batch 2 should rotate to fresh creators rather than repeating Batch 1 verbatim
        assertTrue(batch1.toSet() != batch2.toSet())
        // Both batches should include harvested community creators (100001..100300)
        assertTrue(batch1.any { it in 100001L..100300L })
        assertTrue(batch2.any { it in 100001L..100300L })
    }
}
