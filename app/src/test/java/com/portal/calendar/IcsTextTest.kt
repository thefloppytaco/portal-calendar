package com.portal.calendar

import biweekly.Biweekly
import com.portal.calendar.IcsText.Repeat
import com.portal.calendar.IcsText.Timing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone

class IcsTextTest {
    private val london = ZoneId.of("Europe/London")
    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()
    private val now = at("2026-12-31T00:00:00Z")

    private val stored = """
        BEGIN:VCALENDAR
        BEGIN:VEVENT
        UID:a
        SEQUENCE:2
        SUMMARY:Old name that is long enough to be
          folded over two lines
        DTSTART;TZID=Europe/London:20270105T100000
        DURATION:PT1H
        LOCATION:12 High St\, Town
        ATTENDEE;CN="Smith: J":mailto:j@example.com
        BEGIN:VALARM
        ACTION:DISPLAY
        SUMMARY:Alarm text
        DURATION:PT5M
        END:VALARM
        END:VEVENT
        END:VCALENDAR
    """.trimIndent()

    @Test fun `an edit changes the name and time and keeps the rest`() {
        val out = IcsText.edit(stored, "New; name", Timing(at("2027-01-06T09:00:00Z"), at("2027-01-06T09:45:00Z"), false), london, now)
        val e = Biweekly.parse(out).first().events.single()
        assertEquals("New; name", e.summary.value)
        assertEquals(at("2027-01-06T09:00:00Z"), e.dateStart.value.time)
        assertEquals(at("2027-01-06T09:45:00Z"), e.dateEnd.value.time)
        assertEquals(null, e.duration)
        assertEquals(3, e.sequence.value)
        assertEquals("12 High St, Town", e.location.value)
        for (kept in listOf("ATTENDEE;CN=\"Smith: J\":mailto:j@example.com", "SUMMARY:Alarm text", "DURATION:PT5M", "UID:a"))
            assertTrue(kept, out.contains(kept + "\r\n"))
        assertFalse(out.contains("folded over"))
    }

    @Test fun `a rename leaves the time exactly as written`() {
        val out = IcsText.edit(stored, "New", null, london, now)
        assertTrue(out.contains("DTSTART;TZID=Europe/London:20270105T100000\r\n"))
        assertTrue(out.contains("DURATION:PT1H\r\n"))
    }

    @Test fun `a series can be renamed, with its exceptions, but not moved`() {
        val series = stored.replace("LOCATION:", "RRULE:FREQ=WEEKLY\nLOCATION:")
        val both = series.replace("END:VCALENDAR", "BEGIN:VEVENT\nUID:a\nRECURRENCE-ID:20270112T100000Z\nDTSTART:20270112T110000Z\nSUMMARY:Old\nEND:VEVENT\nEND:VCALENDAR")
        assertEquals(listOf("New", "New"), Biweekly.parse(IcsText.edit(both, "New", null, london, now)).first().events.map { it.summary.value })
        try {
            IcsText.edit(series, "New", Timing(0, 1, false), london, now)
            fail("moved a series")
        } catch (e: IllegalArgumentException) { }
    }

    @Test fun `a weekly event stays at the same local time when the clocks change`() {
        for (zone in listOf("Europe/London", "America/New_York", "Australia/Sydney", "Asia/Karachi")) {
            val id = ZoneId.of(zone)
            val start = java.time.LocalDate.of(2027, 1, 4).atTime(16, 30).atZone(id).toInstant().toEpochMilli()
            val text = IcsText.newEvent("u", "Club", Timing(start, start + 3_600_000, false), Repeat.WEEKLY, id, now)
            val cal = Biweekly.parse(text).first()
            val e = cal.events.single()
            // Read by the zone rules in the file, not by the zone's name.
            val dates = e.getDateIterator(cal.timezoneInfo.getTimezone(e.dateStart).timeZone)
            repeat(60) {
                val local = Instant.ofEpochMilli(dates.next().time).atZone(id)
                assertEquals("$zone week $it", "16:30", local.toLocalTime().toString())
            }
        }
    }

    @Test fun `an all-day event has dates and long names are folded`() {
        val name = "Ünïcode 🎂 ".repeat(20).trim()
        val day = java.time.LocalDate.of(2027, 6, 1).atStartOfDay(london).toInstant().toEpochMilli()
        val text = IcsText.newEvent("u", name, Timing(day, day + 86_400_000, true), Repeat.YEARLY, london, now)
        assertTrue(text.contains("DTSTART;VALUE=DATE:20270601\r\n"))
        assertTrue(text.split("\r\n").all { it.toByteArray().size <= 75 })
        assertEquals(name, Biweekly.parse(text).first().events.single().summary.value)
    }
}
