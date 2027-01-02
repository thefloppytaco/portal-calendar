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

    private fun event(title: String, from: Long) = EventAlarmPlan.Due(EventAlarmPlan.Kind.CALENDAR, title, from)

    private fun items(events: List<EventInstance>, off: Set<String> = emptySet(), leads: Set<Int> = setOf(0)) =
        EventAlarmPlan.events(events, off, leads) { start, laterDay -> (if (laterDay) "day " else "") + "@$start" }

    private fun next(events: List<EventInstance>, lastRung: Long, now: Long) =
        EventAlarmPlan.next(items(events), lastRung, now)

    @Test fun `picks the earliest upcoming start`() {
        val r = next(listOf(ev(now + 9 * min, "b"), ev(now + 5 * min, "a")), 0, now)
        assertEquals(EventAlarmPlan.Ring(now + 5 * min, listOf(event("a", now + 5 * min))), r)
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
        val items = items(listOf(ev(now, "a", feed = "Work"), ev(now, "b", feed = "Family")), setOf("Work"))
        assertEquals(listOf("b"), items.map { it.due.title })
    }

    @Test fun `a title with colons survives the trip through an Intent`() {
        val due = EventAlarmPlan.Due(EventAlarmPlan.Kind.CHORE, "Start: Bins: green · Ann", now)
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

    @Test fun `rings before and at the start, and early rings name the time`() {
        val at = now + 60 * min
        val all = items(listOf(ev(at, "Dentist")), leads = setOf(0, 10)).sortedBy { it.at }
        assertEquals(listOf(at - 10 * min, at), all.map { it.at })
        assertEquals(listOf("@$at  Dentist", "Dentist"), all.map { it.due.title })
        assertEquals(emptyList<EventAlarmPlan.Item>(), items(listOf(ev(at)), leads = emptySet()))
    }

    private fun chore(names: String) = EventAlarmPlan.Item(now, EventAlarmPlan.Due(
        EventAlarmPlan.Kind.CHORE, "Start: Tidy$names", now))

    @Test fun `a snooze comes back later with whoever is still not done`() {
        val z = listOf(EventAlarmPlan.Item(now + 5 * min, chore(" · Ann, Bo").due))
        val back = EventAlarmPlan.snoozed(z, listOf(chore(" · Bo")))
        assertEquals(listOf(EventAlarmPlan.Item(now + 5 * min, chore(" · Bo").due)), back)
        assertEquals(now + 5 * min, EventAlarmPlan.next(back + chore(" · Bo"), now, now + min)!!.at)
    }

    @Test fun `a snoozed chore two people share comes back for both`() {
        val both = listOf(chore(" · Ann"), chore(" · Bo"))
        val z = both.map { EventAlarmPlan.Item(now + 5 * min, it.due) }
        assertEquals(both.map { it.due }, EventAlarmPlan.next(EventAlarmPlan.snoozed(z, both), now, now + min)!!.due)
    }

    @Test fun `a snoozed early ring gives way to the ring at the start`() {
        val start = now + 5 * min
        fun back(at: Long, leads: Set<Int>): List<EventAlarmPlan.Item> {
            val live = items(listOf(ev(start, "Dentist")), leads = leads)
            return EventAlarmPlan.snoozed(listOf(EventAlarmPlan.Item(at, live.first { it.at == now }.due)), live)
        }
        assertEquals(0, back(start + 1, setOf(0, 5)).size)
        assertEquals(1, back(start - 1, setOf(0, 5)).size) // back before the start
        assertEquals(1, back(start + 1, setOf(5)).size) // no ring at the start
    }

    @Test fun `an early ring names the day only when the event is on a later one`() {
        val at = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 10, 0, 5, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        fun title(start: Long, lead: Int) = items(listOf(ev(start, "Dentist")), leads = setOf(lead)).single().due.title
        assertEquals("@$at  Dentist", title(at, 5))
        assertEquals("day @$at  Dentist", title(at, 10))
        assertEquals("day @$at  Dentist", title(at, 24 * 60))
    }

    @Test fun `a snoozed item ticked off, moved or deleted stays quiet`() {
        val z = listOf(EventAlarmPlan.Item(now + 5 * min, chore(" · Ann").due))
        assertEquals(emptyList<EventAlarmPlan.Item>(), EventAlarmPlan.snoozed(z, emptyList()))
        val dentist = items(listOf(ev(now, "Dentist")))
        val moved = items(listOf(ev(now + 60 * min, "Dentist")))
        assertEquals(emptyList<EventAlarmPlan.Item>(), EventAlarmPlan.snoozed(dentist, moved))
    }

    @Test fun `snoozing twice still finds the original`() {
        val live = items(listOf(ev(now, "Dentist")))
        val once = EventAlarmPlan.snoozed(listOf(EventAlarmPlan.Item(now + 5 * min, live[0].due)), live)
        val twice = EventAlarmPlan.snoozed(listOf(EventAlarmPlan.Item(now + 10 * min, once[0].due)), live)
        assertEquals(now + 10 * min, twice.single().at)
    }
}
