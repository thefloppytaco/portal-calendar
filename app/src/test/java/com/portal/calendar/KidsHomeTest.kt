package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class KidsHomeTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    @Test fun `says when the next event is`() {
        val now = at("2027-01-02T16:20:30")
        fun say(s: String) = KidsHome.whenText(at(s), now, "T", zone)
        assertEquals("in 1 minute, T", say("2027-01-02T16:21:00"))
        assertEquals("in 40 minutes, T", say("2027-01-02T17:00:00"))
        assertEquals("at T", say("2027-01-02T18:30:00"))
        assertEquals("tomorrow, T", say("2027-01-03T00:30:00").replace("in 1 minute", "?"))
        assertEquals("Wednesday, T", say("2027-01-06T09:00:00"))
        assertEquals("20 Jan, T", say("2027-01-20T09:00:00"))
    }

    @Test fun `panels are always light enough to read`() {
        for (c in listOf(0x000000, 0x333A45, 0xE0488B, 0xFF0000, 0x0000FF, 0xFFC44D)) {
            val p = KidsStyle.panel(c)
            assertTrue((Palette.luminance(p) + .05) / (Palette.luminance(KidsStyle.INK) + .05) >= 7)
        }
        assertEquals(0xFFFFC44D.toInt(), KidsStyle.panel(0xFFC44D))
    }
}
