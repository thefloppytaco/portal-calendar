package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class EventAlarmPlanTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun ev(start: Long, title: String = "e", allDay: Boolean = false, feed: String = "feed") =
        EventInstance(start, start + 30 * min, allDay, title, null, feed, 0)

    private fun event(title: String) = EventAlarmPlan.Due(EventAlarmPlan.Kind.CALENDAR, title)

    private fun next(events: List<EventInstance>, lastRung: Long, now: Long) =
        EventAlarmPlan.next(EventAlarmPlan.events(events, emptySet()), lastRung, now)

    @Test fun `picks the earliest upcoming start`() {
        val r = next(listOf(ev(now + 9 * min, "b"), ev(now + 5 * min, "a")), 0, now)
        assertEquals(EventAlarmPlan.Ring(now + 5 * min, listOf(event("a"))), r)
    }

    @Test fun `all-day events never ring`() =
        assertNull(next(listOf(ev(now + min, allDay = true)), 0, now))

    @Test fun `events starting together ring once, each named once`() {
        val at = now + min
        val r = next(listOf(ev(at, "a"), ev(at, "a"), ev(at, "b")), 0, now)
        assertEquals(listOf("a", "b"), r!!.due.map { it.title })
    }

    @Test fun `a start that already rang is skipped`() {
        val r = next(listOf(ev(now, "rang"), ev(now + min, "next")), now, now)
        assertEquals(listOf("next"), r!!.due.map { it.title })
    }

    @Test fun `a start missed moments ago still rings, an old one does not`() {
        assertEquals(now - min, next(listOf(ev(now - min)), 0, now)!!.at)
        assertNull(next(listOf(ev(now - 3 * min)), 0, now))
    }

    @Test fun `setting the clock back does not silence later events`() =
        assertEquals(now + min, next(listOf(ev(now + min)), now + 60 * min, now)!!.at)

    @Test fun `an alarm rings once, even a little late, but not hours late`() {
        assertTrue(EventAlarmPlan.stillRings(now, 0, now))
        assertTrue(EventAlarmPlan.stillRings(now, now - 60 * min, now + 9 * min)) // delayed by doze
        assertFalse(EventAlarmPlan.stillRings(now, now, now)) // a second sync armed it again
        assertFalse(EventAlarmPlan.stillRings(now, 0, now + 5 * 60 * min)) // clock moved forward
    }

    @Test fun `a repeat after the clock steps back does not hide the next event`() {
        val events = listOf(ev(now, "rang"), ev(now + 5 * min, "next"))
        assertEquals(now, next(events, now, now - 10_000)!!.at) // armed again, then refused by stillRings
        assertEquals(now + 5 * min, next(events, now, now)!!.at)
    }

    @Test fun `a calendar switched off stays quiet`() {
        val items = EventAlarmPlan.events(listOf(ev(now, "a", feed = "Work"), ev(now, "b", feed = "Family")), setOf("Work"))
        assertEquals(listOf("b"), items.map { it.due.title })
    }

    @Test fun `a title with colons survives the trip through an Intent`() {
        val due = EventAlarmPlan.Due(EventAlarmPlan.Kind.CHORE, "Start: Bins: green · Ann")
        assertEquals(due, EventAlarmPlan.Due.decode(due.encoded))
    }

    @Test fun `reads times and rejects anything else`() {
        assertEquals(450, EventAlarmPlan.minutes("07:30"))
        assertEquals(1439, EventAlarmPlan.minutes("23:59"))
        for (bad in listOf("", "7:30", "24:00", "07:60", "07:30:00")) assertNull(EventAlarmPlan.minutes(bad))
    }

    @Test fun `a weekday can have its own time, or none`() {
        val utc = TimeZone.getTimeZone("UTC")
        val days = EventAlarmPlan.daily(now, utc) {
            when (it) { Calendar.SATURDAY -> 540; Calendar.SUNDAY -> null; else -> 450 }
        }
        assertEquals(7, days.size) // 8 days with one Sunday, as now is a Friday
        for (d in days) assertEquals(if (d.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY) 9 else 7, d.get(Calendar.HOUR_OF_DAY))
    }

    @Test fun `a daily time follows the clock across a daylight saving change`() {
        val london = TimeZone.getTimeZone("Europe/London")
        val start = Calendar.getInstance(london).apply { clear(); set(2027, Calendar.MARCH, 27, 12, 0) }
        val days = EventAlarmPlan.daily(start.timeInMillis, london) { 450 }
        assertEquals(8, days.size)
        assertEquals(listOf(27, 28, 29), days.take(3).map { it.get(Calendar.DAY_OF_MONTH) })
        assertTrue(days.all { it.get(Calendar.HOUR_OF_DAY) == 7 && it.get(Calendar.MINUTE) == 30 })
        assertEquals(23 * 60 * min, days[1].timeInMillis - days[0].timeInMillis)
    }
}
