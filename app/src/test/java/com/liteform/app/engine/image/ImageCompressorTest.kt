package com.liteform.app.engine.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCompressorTest {

    private val compressor = ImageCompressor()

    @Test
    fun findsHighestQualityUnderMaxBytes() {
        // Synthetic size curve: quality * 1000 bytes (30 KB at q=30 .. 95 KB at q=95)
        val res = compressor.findBestQuality(
            minBytes = null,
            maxBytes = 50_000,
            lowQuality = 30,
            highQuality = 95
        ) { q -> ByteArray(q * 1000) }

        assertTrue(res.fitsUnderMax)
        assertTrue(res.fitsInRange)
        assertEquals(50, res.quality)
        assertEquals(50_000, res.bytes.size)
    }

    @Test
    fun landsInsideMinAndMaxRange() {
        val res = compressor.findBestQuality(
            minBytes = 40_000,
            maxBytes = 50_000,
            lowQuality = 30,
            highQuality = 95
        ) { q -> ByteArray(q * 1000) }

        assertTrue(res.fitsUnderMax)
        assertTrue(res.fitsInRange)
        assertTrue(res.bytes.size in 40_000..50_000)
        assertFalse(res.smallerThanMinAtMaxQuality)
    }

    @Test
    fun reportsSmallerThanMinWithoutUpscaling() {
        // Always 12 KB even at quality 95.
        val res = compressor.findBestQuality(
            minBytes = 20_000,
            maxBytes = 50_000,
            lowQuality = 30,
            highQuality = 95
        ) { ByteArray(12_000) }

        assertTrue(res.fitsUnderMax)
        assertTrue(res.smallerThanMinAtMaxQuality)
        assertEquals(95, res.quality)
        assertEquals(12_000, res.bytes.size)
    }

    @Test
    fun signalsWhenEvenMinimumQualityExceedsMax() {
        // Always 80 KB even at quality 30.
        val res = compressor.findBestQuality(
            minBytes = 20_000,
            maxBytes = 50_000,
            lowQuality = 30,
            highQuality = 95
        ) { ByteArray(80_000) }

        assertFalse(res.fitsUnderMax)
        assertFalse(res.fitsInRange)
        assertEquals(30, res.quality)
        assertEquals(80_000, res.bytes.size)
    }
}
