package com.portal.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Whose turn a shared chore is. Pure date maths, so Portals agree without storing a pointer. */
object ChoreTurns {
    const val EACH_TIME = "each"
    const val EACH_WEEK = "week"

    /**
     * The one of [people] whose turn it is on [date], the first going on the first due day from [start].
     * [days] and [weekStart] are Calendar day numbers (1 = Sunday).
     */
    fun whose(people: List<String>, mode: String, days: Set<Int>, start: LocalDate, date: LocalDate, weekStart: Int): String {
        if (people.isEmpty()) return ""
        if (date <= start) return people[0]
        val turn = if (mode == EACH_WEEK) {
            val first = TemporalAdjusters.previousOrSame(DayOfWeek.of((weekStart + 5) % 7 + 1))
            val firstDue = (0L..6L).map { start.plusDays(it) }
                .firstOrNull { it.dayOfWeek.value % 7 + 1 in days } ?: start
            // Negative when asked about a day before firstDue.
            ChronoUnit.WEEKS.between(firstDue.with(first), date.with(first)).coerceAtLeast(0)
        } else {
            val span = ChronoUnit.DAYS.between(start, date)
            span / 7 * days.size + (0 until span % 7).count { start.plusDays(it).dayOfWeek.value % 7 + 1 in days }
        }
        return people[(turn % people.size).toInt()]
    }
}
