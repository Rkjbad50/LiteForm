package com.liteform.app.engine.image

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageResizerTest {

    private val resizer = ImageResizer()

    @Test
    fun keepModeReturnsOriginalDimensions() {
        val (w, h) = resizer.calculateTargetSize(2000, 1000, ResizeSpec(mode = ResizeMode.NONE))
        assertEquals(2000, w)
        assertEquals(1000, h)
    }

    @Test
    fun percentModeScalesProportionally() {
        val (w, h) = resizer.calculateTargetSize(1000, 800, ResizeSpec(mode = ResizeMode.PERCENT, percent = 50))
        assertEquals(500, w)
        assertEquals(400, h)
    }

    @Test
    fun fitBoxNeverUpscalesSmallerImage() {
        val (w, h) = resizer.calculateTargetSize(
            400, 300,
            ResizeSpec(mode = ResizeMode.FIT_BOX, widthPx = 1200, heightPx = 1200)
        )
        assertEquals(400, w)
        assertEquals(300, h)
    }

    @Test
    fun fitBoxPreservesAspectRatioWhenDownscaling() {
        val (w, h) = resizer.calculateTargetSize(
            2000, 1000,
            ResizeSpec(mode = ResizeMode.FIT_BOX, widthPx = 1000, heightPx = 1000)
        )
        assertEquals(1000, w)
        assertEquals(500, h)
    }

    @Test
    fun exactPixelsRespectsAspectLock() {
        val (w, h) = resizer.calculateTargetSize(
            2000, 1000,
            ResizeSpec(mode = ResizeMode.EXACT_PX, widthPx = 800, heightPx = 800, keepAspectRatio = true)
        )
        assertEquals(800, w)
        assertEquals(400, h)
    }

    @Test
    fun exactPixelsAllowsExactStretchWhenUnlocked() {
        val (w, h) = resizer.calculateTargetSize(
            2000, 1000,
            ResizeSpec(mode = ResizeMode.EXACT_PX, widthPx = 300, heightPx = 500, keepAspectRatio = false)
        )
        assertEquals(300, w)
        assertEquals(500, h)
    }
}
