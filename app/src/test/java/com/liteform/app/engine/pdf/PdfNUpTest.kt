package com.liteform.app.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfNUpTest {

    private val nup = PdfNUp()

    @Test
    fun blankRangeIncludesAllPages() {
        assertEquals(listOf(0, 1, 2, 3), nup.parsePageRange("", 4))
        assertEquals(listOf(0, 1, 2, 3), nup.parsePageRange("All pages", 4))
    }

    @Test
    fun parsesRangesAndSinglePages() {
        assertEquals(
            listOf(0, 1, 2, 5, 8, 9),
            nup.parsePageRange("1-3, 6, 9-10", 12)
        )
    }

    @Test
    fun clampsOutOfBoundsAndDeduplicates() {
        assertEquals(
            listOf(0, 1, 2, 3, 4),
            nup.parsePageRange("1-4, 3-99", 5)
        )
    }
}
