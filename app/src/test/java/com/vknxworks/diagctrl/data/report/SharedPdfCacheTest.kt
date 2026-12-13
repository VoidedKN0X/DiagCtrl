package com.vknxworks.diagctrl.data.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SharedPdfCacheTest {
    private fun cache() = Files.createTempDirectory("diag").toFile().let { SharedPdfCache(SharedPdfCache.dirIn(it)) to SharedPdfCache.dirIn(it) }

    @Test
    fun newShareDeletesTheEarlierCopy() {
        val (cache, dir) = cache()
        cache.newFile("a.pdf").writeText("first")
        cache.newFile("b.pdf").writeText("second")
        assertEquals(listOf("b.pdf"), dir.listFiles()!!.map { it.name })
    }

    @Test
    fun timedCleanupDeletesItsOwnShare() {
        val (cache, dir) = cache()
        cache.newFile("a.pdf").writeText("x")
        assertTrue(cache.clearIfStill(cache.current))
        assertEquals(0, dir.listFiles()!!.size)
    }

    @Test
    fun timedCleanupLeavesANewerShareAlone() {
        val (cache, dir) = cache()
        cache.newFile("a.pdf").writeText("x")
        val first = cache.current
        cache.newFile("b.pdf").writeText("y")
        assertFalse(cache.clearIfStill(first))
        assertEquals(listOf("b.pdf"), dir.listFiles()!!.map { it.name })
    }

    @Test
    fun clearWithoutAnyShareIsFine() {
        val (cache, _) = cache()
        cache.clear()
    }
}
