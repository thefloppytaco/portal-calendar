package com.portal.calendar

/** Which events ring next, and when. Pure logic, so it is unit-tested without Android. */
object EventAlarmPlan {
    /**
     * An event that started this recently still rings if it hasn't yet: covers a sync that
     * lands exactly at the start time, a reboot, or an event added at the last minute.
     */
    const val GRACE_MS = 2 * 60_000L

    data class Ring(val at: Long, val titles: List<String>)

    /**
     * The earliest start still to ring, with every event starting at that moment. All-day
     * events never ring. [lastRung] is the start time most recently rung, 0 if none.
     */
    fun next(events: List<EventInstance>, lastRung: Long, now: Long): Ring? {
        // A lastRung in the future means the clock was set back: ignore it.
        val after = if (lastRung > now) now - GRACE_MS else maxOf(lastRung, now - GRACE_MS)
        val due = events.filter { !it.allDay && it.start > after }
        val at = due.minOfOrNull { it.start } ?: return null
        // The same event is often on several family members' calendars: name it once.
        return Ring(at, due.filter { it.start == at }.map { it.title }.distinct())
    }
}
