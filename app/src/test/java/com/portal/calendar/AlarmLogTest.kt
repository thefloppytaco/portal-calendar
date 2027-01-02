package com.portal.calendar

import com.portal.calendar.AlarmLog.Entry
import com.portal.calendar.AlarmLog.State
import com.portal.calendar.EventAlarmPlan.Due
import com.portal.calendar.EventAlarmPlan.Item
import com.portal.calendar.EventAlarmPlan.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmLogTest {
    private val min = 60_000L
    private val now = 1000 * min
    private fun item(at: Long, title: String = "Start: morning routine · Ann, Bo", from: Long = at) = Item(at, Due(Kind.ROUTINE, title, from))
    private fun plan(log: List<Entry>, vararg items: Item, at: Long = now) = AlarmLog.plan(log, items.toList(), at - 2 * min, now + 500 * min, at)
    private fun states(log: List<Entry>, at: Long, ringing: Boolean = false) = log.map { AlarmLog.state(it, ringing, at) }

    @Test fun `someone finishing first changes the names, not the alarm`() {
        val log = plan(plan(emptyList(), item(now + 9 * min)), item(now + 9 * min, "Start: morning routine · Bo"))
        assertEquals(listOf("Start: morning routine · Bo"), log.map { it.title })
    }

    @Test fun `ticked off before its time is not needed, and comes back if it is unticked`() {
        val off = plan(plan(emptyList(), item(now + 9 * min)))
        assertEquals(listOf(State.OFF), states(off, now + 20 * min))
        assertEquals(listOf(State.WAITING), states(plan(off, item(now + 9 * min)), now))
    }

    @Test fun `one that never rang says so`() {
        val log = plan(emptyList(), item(now + 9 * min))
        assertEquals(listOf(State.WAITING), states(log, now + 10 * min))
        assertEquals(listOf(State.SILENT), states(plan(log, at = now + 20 * min), now + 20 * min))
    }

    @Test fun `ringing, snoozing and ringing again are all kept`() {
        val at = now + 9 * min
        val rang = AlarmLog.rang(plan(emptyList(), item(at)), at, false, at)
        assertEquals(listOf(State.RINGING), states(rang, at, ringing = true))
        val again = plan(AlarmLog.ended(rang, "snooze", at + min), item(at + 6 * min, from = at), at = at + min)
        assertEquals(listOf(State.RANG, State.WAITING), states(again, at + min))
        assertEquals(listOf("snooze" to false, "" to true), again.map { it.how to it.snoozed })
    }

    @Test fun `an alarm the app was closed during is cut off, not stopped later`() {
        val log = AlarmLog.rang(plan(emptyList(), item(now + min), item(now + 9 * min)), now + min, false, now + min)
        val next = AlarmLog.ended(AlarmLog.rang(log, now + 9 * min, false, now + 9 * min), "stop", now + 10 * min)
        assertEquals(listOf("cut", "stop"), next.map { it.how })
    }
}
