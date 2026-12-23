package com.liteform.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckThrottleTest {

    private val hour = 60L * 60L * 1000L
    private val now = 1_700_000_000_000L

    @Test
    fun intervalIsExactly24Hours() {
        assertEquals(24L * hour, UPDATE_CHECK_INTERVAL_MS)
    }

    @Test
    fun dueWhenNeverChecked() {
        assertTrue(isUpdateCheckDue(0L, now))
        assertTrue(isUpdateCheckDue(-1L, now))
    }

    @Test
    fun notDueWithin24Hours() {
        assertFalse(isUpdateCheckDue(now - hour, now))
        assertFalse(isUpdateCheckDue(now - (23 * hour + 59 * 60 * 1000L), now))
        assertFalse(isUpdateCheckDue(now, now))
    }

    @Test
    fun dueAtExactly24HoursAndAfter() {
        assertTrue(isUpdateCheckDue(now - UPDATE_CHECK_INTERVAL_MS, now))
        assertTrue(isUpdateCheckDue(now - 48 * hour, now))
    }

    @Test
    fun notDueWhenClockMovesBackwards() {
        assertFalse(isUpdateCheckDue(now + hour, now))
    }
}
