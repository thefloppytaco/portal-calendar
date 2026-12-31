package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ChoreTurnsTest {
    private val abc = listOf("a", "b", "c")
    private val monday = LocalDate.of(2026, 12, 28)
    private val everyDay = (1..7).toSet()

    private fun turns(mode: String, days: Set<Int>, count: Int, weekStart: Int = 2) =
        (0L until count).map { monday.plusDays(it) }
            .filter { it.dayOfWeek.value % 7 + 1 in days }
            .joinToString("") { ChoreTurns.whose(abc, mode, days, monday, it, weekStart) }

    @Test fun `changes every day for a daily chore`() =
        assertEquals("abcabcabca", turns(ChoreTurns.EACH_TIME, everyDay, 10))

    @Test fun `days without the chore don't use up a turn`() =
        assertEquals("abcabc", turns(ChoreTurns.EACH_TIME, setOf(2, 4, 6), 14))

    @Test fun `changes on the first day of the week`() {
        assertEquals("aaaaaaabbbbbbbcccccccaa", turns(ChoreTurns.EACH_WEEK, everyDay, 23))
        assertEquals("aaaaaabbbbbbbc", turns(ChoreTurns.EACH_WEEK, everyDay, 14, weekStart = 1))
    }

    @Test fun `a weekly chore added after its last day this week still starts with the first person`() {
        val saturday = LocalDate.of(2027, 1, 2)
        val monToFri = setOf(2, 3, 4, 5, 6)
        fun on(day: Int, weekStart: Int) = ChoreTurns.whose(
            abc, ChoreTurns.EACH_WEEK, monToFri, saturday, LocalDate.of(2027, 1, day), weekStart)
        for (weekStart in 1..7)
            assertEquals("week starts on $weekStart", "a", on(4, weekStart))
        // Sunday the 3rd is before the first due day, and in the week before it when weeks start on Monday.
        assertEquals("aaabbc", listOf(2, 3, 8, 11, 15, 18).joinToString("") { on(it, 2) })
    }

    @Test fun `starts with the first person, even if asked about an earlier day`() =
        assertEquals("a", ChoreTurns.whose(abc, ChoreTurns.EACH_TIME, everyDay, monday, monday.minusDays(3), 2))

    @Test fun `nobody left to take a turn`() =
        assertEquals("", ChoreTurns.whose(emptyList(), ChoreTurns.EACH_TIME, everyDay, monday, monday, 2))
}
