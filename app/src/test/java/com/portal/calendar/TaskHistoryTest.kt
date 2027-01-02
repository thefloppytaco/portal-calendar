package com.portal.calendar

import com.portal.calendar.TaskHistory.State
import com.portal.calendar.TaskHistory.Task
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TaskHistoryTest {
    private val zone = ZoneId.of("Europe/London")
    private val day = LocalDate.parse("2027-03-28") // the clocks go forward at 01:00
    private fun at(hhmm: String, on: LocalDate = day) = on.atTime(java.time.LocalTime.parse(hhmm)).atZone(zone).toInstant().toEpochMilli()
    private fun task(by: String = "17:30", done: String? = null, id: String = "a") =
        Task("chore", id, "Tidy", "", "m", by, done != null, done?.takeIf { it != "?" }?.let { at(it) } ?: 0)
    private fun state(t: Task, now: Long = at("12:00")) = TaskHistory.state(t, day, now, zone)

    @Test fun `a tick after its time is late by that much`() {
        assertEquals(State.LATE to 35L, state(task(done = "18:05")))
        assertEquals(State.DONE to 0L, state(task(done = "17:30")))
        assertEquals(State.DONE to 0L, state(task(done = "07:00")))
    }

    @Test fun `without a time, or without knowing when, nothing is late`() {
        assertEquals(State.DONE to 0L, state(task(by = "", done = "23:00")))
        assertEquals(State.DONE to 0L, state(task(done = "?")))
    }

    @Test fun `something left undone is overdue that day and missed once it's over`() {
        assertEquals(State.TODO to 0L, state(task()))
        assertEquals(State.OVERDUE to 0L, state(task(), at("17:31")))
        assertEquals(State.TODO to 0L, state(task(by = ""), at("23:59")))
        assertEquals(State.MISSED to 0L, state(task(by = ""), at("00:00", day.plusDays(1))))
    }

    @Test fun `removing a chore keeps it only if it was finished`() {
        val kept = TaskHistory.merge(listOf(task(done = "09:00", id = "a"), task(id = "b"), task(id = "c")), listOf(task(done = "10:00", id = "c")))
        assertEquals(listOf("c", "a"), kept.map { it.id })
        assertEquals(at("10:00"), kept[0].at)
    }
}
