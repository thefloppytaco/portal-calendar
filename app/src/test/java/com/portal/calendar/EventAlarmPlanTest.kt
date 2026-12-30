package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventAlarmPlanTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun ev(start: Long, title: String = "e", allDay: Boolean = false) =
        EventInstance(start, start + 30 * min, allDay, title, null, "feed", 0)

    @Test fun `picks the earliest upcoming start`() {
        val r = EventAlarmPlan.next(listOf(ev(now + 9 * min, "b"), ev(now + 5 * min, "a")), 0, now)
        assertEquals(EventAlarmPlan.Ring(now + 5 * min, listOf("a")), r)
    }

    @Test fun `all-day events never ring`() =
        assertNull(EventAlarmPlan.next(listOf(ev(now + min, allDay = true)), 0, now))

    @Test fun `events starting together ring once, each named once`() {
        val at = now + min
        val r = EventAlarmPlan.next(listOf(ev(at, "a"), ev(at, "a"), ev(at, "b")), 0, now)
        assertEquals(listOf("a", "b"), r!!.titles)
    }

    @Test fun `a start that already rang is skipped`() {
        val r = EventAlarmPlan.next(listOf(ev(now, "rang"), ev(now + min, "next")), now, now)
        assertEquals(listOf("next"), r!!.titles)
    }

    @Test fun `a start missed moments ago still rings, an old one does not`() {
        assertEquals(now - min, EventAlarmPlan.next(listOf(ev(now - min)), 0, now)!!.at)
        assertNull(EventAlarmPlan.next(listOf(ev(now - 3 * min)), 0, now))
    }

    @Test fun `setting the clock back does not silence later events`() =
        assertEquals(now + min, EventAlarmPlan.next(listOf(ev(now + min)), now + 60 * min, now)!!.at)
}
