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
        TEST(""), TIMER("⏲ Timer"), CALENDAR("📅 Calendar"), CHORE("⭐ Chores"), ROUTINE("✅ Routines")
    }

    /**
     * One line on the alarm screen. [from] is when it was first due, which a snooze doesn't
     * change. [encoded] is how it travels in an Intent.
     */
    data class Due(val kind: Kind, val title: String, val from: Long) {
        val encoded get() = "${kind.name}:$from:$title"

        companion object {
            fun decode(s: String): Due {
                val (kind, from, title) = s.split(":", limit = 3)
                return Due(Kind.valueOf(kind), title, from.toLong())
            }
        }
    }

    data class Item(val at: Long, val due: Due)
    data class Ring(val at: Long, val due: List<Due>)

    /**
     * The earliest moment still to ring, with everything due at that moment. [lastRung] is
     * the moment most recently rung, 0 if none.
     */
    fun next(items: List<Item>, lastRung: Long, now: Long): Ring? {
        val due = items.filter { it.at > after(lastRung, now) }
        val at = due.minOfOrNull { it.at } ?: return null
        // The same event is often on several family members' calendars: name it once.
        return Ring(at, due.filter { it.at == at }.map { it.due }.distinct())
    }

    /** Only what is due later than this can still ring. */
    fun after(lastRung: Long, now: Long): Long =
        // A lastRung in the future means the clock was set back: ignore it.
        if (lastRung > now) now - GRACE_MS else maxOf(lastRung, now - GRACE_MS)

    /** Whether an alarm set for [at] should sound when it arrives at [now]. */
    fun stillRings(at: Long, lastRung: Long, now: Long) = at != lastRung && now - at < LATE_MS

    /**
     * Timed events on calendars not in [offCalendars], once for each of [leads] (minutes
     * before the start; 0 = at the start). All-day events never ring. Early rings name the
     * start time, worded by [clock], which stays true however long they are snoozed. [clock]
     * is also told whether the start is on a later day than the ring, so it can name the day.
     */
    fun events(events: List<EventInstance>, offCalendars: Set<String>, leads: Set<Int>,
               clock: (start: Long, laterDay: Boolean) -> String): List<Item> =
        events.filter { !it.allDay && it.feedName !in offCalendars }.flatMap { ev ->
            leads.map { lead ->
                val at = ev.start - lead * 60_000L
                Item(at, Due(Kind.CALENDAR, if (lead == 0) ev.title
                    else "${clock(ev.start, day(ev.start) > day(at))}$TITLE${ev.title}", at))
            }
        }

    /** Counts days by the local clock. */
    private fun day(at: Long) = (at + TimeZone.getDefault().getOffset(at)) / (24 * 60 * 60_000L)

    /**
     * Snoozed rings that still matter, found again in [items] so that something ticked off,
     * moved or deleted since stays quiet, and a shorter list of names is the one shown.
     * One snooze can match several items: a chore shared by two people is two chores.
     */
    // shortcut: a chore or routine snoozed past midnight is dropped at the next arm, because
    // [daily] starts at today; keeping it would need yesterday's ticks too.
    fun snoozed(snoozes: List<Item>, items: List<Item>): List<Item> = snoozes.flatMap { z ->
        if (z.due.kind == Kind.TEST) return@flatMap listOf(z)
        if (items.any { startsBefore(z, it) }) return@flatMap emptyList()
        items.filter { it.due.from == z.due.from && it.due.kind == z.due.kind && what(it) == what(z) }
            .map { Item(z.at, it.due) }
    }

    /** [z] is an early ring, and [i] the same event's ring at its start, which comes first. */
    private fun startsBefore(z: Item, i: Item) =
        z.due.kind == Kind.CALENDAR && i.due.kind == Kind.CALENDAR &&
            i.due.from > z.due.from && i.due.from <= z.at && z.due.title.endsWith(TITLE + i.due.title)

    /** The title without the names after it, which change as each person finishes. */
    private fun what(i: Item) =
        if (i.due.kind == Kind.CALENDAR) i.due.title else i.due.title.substringBeforeLast(NAMES)

    /** Goes between an early ring's start time and the event's title. */
    private const val TITLE = "  "

    /** Goes between what is due and whose it is. */
    const val NAMES = " · "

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
