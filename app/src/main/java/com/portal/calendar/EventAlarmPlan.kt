package com.portal.calendar

import java.util.Calendar
import java.util.TimeZone

/** What rings next, and when. Pure logic, so it is unit-tested without Android. */
object EventAlarmPlan {
    /**
     * Something due this recently still rings if it hasn't yet: covers a sync that lands
     * exactly at the start time, a reboot, or an event added at the last minute.
     */
    const val GRACE_MS = 2 * 60_000L

    /** An alarm arriving later than this was let loose by a clock change; Android's own delays are shorter. */
    private const val LATE_MS = 15 * 60_000L

    /** What an alarm is for, in the order the alarm screen lists them. */
    enum class Kind(val heading: String) {
        TEST(""), CALENDAR("📅 Calendar"), CHORE("⭐ Chores"), ROUTINE("✅ Routines")
    }

    /** One line on the alarm screen. [encoded] is how it travels in an Intent. */
    data class Due(val kind: Kind, val title: String) {
        val encoded get() = "${kind.name}:$title"

        companion object {
            fun decode(s: String) = Due(Kind.valueOf(s.substringBefore(':')), s.substringAfter(':'))
        }
    }

    data class Item(val at: Long, val due: Due)
    data class Ring(val at: Long, val due: List<Due>)

    /**
     * The earliest moment still to ring, with everything due at that moment. [lastRung] is
     * the moment most recently rung, 0 if none.
     */
    fun next(items: List<Item>, lastRung: Long, now: Long): Ring? {
        // A lastRung in the future means the clock was set back: ignore it.
        val after = if (lastRung > now) now - GRACE_MS else maxOf(lastRung, now - GRACE_MS)
        val due = items.filter { it.at > after }
        val at = due.minOfOrNull { it.at } ?: return null
        // The same event is often on several family members' calendars: name it once.
        return Ring(at, due.filter { it.at == at }.map { it.due }.distinct())
    }

    /** Whether an alarm set for [at] should sound when it arrives at [now]. */
    fun stillRings(at: Long, lastRung: Long, now: Long) = at != lastRung && now - at < LATE_MS

    /** Timed events on calendars not in [offCalendars]. All-day events never ring. */
    fun events(events: List<EventInstance>, offCalendars: Set<String>): List<Item> =
        events.filter { !it.allDay && it.feedName !in offCalendars }.map { Item(it.start, Due(Kind.CALENDAR, it.title)) }

    /** "HH:mm" as minutes after midnight, or null if it isn't a time. */
    fun minutes(hhmm: String): Int? {
        val m = Regex("([01]\\d|2[0-3]):([0-5]\\d)").matchEntire(hhmm) ?: return null
        return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
    }

    /** [hhmm] if it's a time or empty (no ring); otherwise an error for the setup page. */
    fun checkTime(hhmm: String): String {
        if (hhmm.isNotEmpty() && minutes(hhmm) == null) throw IllegalArgumentException("that isn't a valid time")
        return hhmm
    }

    /**
     * [minutes] after midnight, by the clock, on each of the 8 days from [now]'s. It is asked
     * per Calendar.DAY_OF_WEEK; null leaves that day out.
     */
    fun daily(now: Long, tz: TimeZone = TimeZone.getDefault(), minutes: (weekday: Int) -> Int?): List<Calendar> =
        (0..7).mapNotNull { ahead ->
            val day = Calendar.getInstance(tz).apply { timeInMillis = now; add(Calendar.DAY_OF_MONTH, ahead) }
            val m = minutes(day.get(Calendar.DAY_OF_WEEK)) ?: return@mapNotNull null
            day.apply {
                set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
        }
}
