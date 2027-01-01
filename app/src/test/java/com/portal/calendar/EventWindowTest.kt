package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EventWindowTest {
    @Test fun `a real day and time are kept`() {
        val (start, end) = CalDav.eventWindow("2028-02-29", "9:05", 90, false)
        assertEquals("2028-02-29T09:05", java.time.LocalDateTime.ofInstant(
            java.time.Instant.ofEpochMilli(start), java.time.ZoneId.systemDefault()).toString())
        assertEquals(90 * 60_000L, end - start)
    }

    @Test fun `days and times that don't exist are refused, not moved`() {
        for (date in listOf("2027-02-30", "2027-13-01", "tomorrow", ""))
            assertThrows(IllegalArgumentException::class.java) { CalDav.eventWindow(date, null, 60, true) }
        for (time in listOf("25:00", "9:75", "3pm", ""))
            assertThrows(IllegalArgumentException::class.java) { CalDav.eventWindow("2027-01-02", time, 60, false) }
    }

    @Test fun `an event never ends before it starts`() {
        val (start, end) = CalDav.eventWindow("2027-01-02", "10:00", -30, false)
        assertEquals(60_000L, end - start)
    }
}
