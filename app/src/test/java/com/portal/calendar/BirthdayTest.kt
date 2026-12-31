package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.MonthDay

class BirthdayTest {
    private val ann = Birthday("Ann", MonthDay.of(1, 12), 2018)
    private val newYearsEve = LocalDate.of(2026, 12, 31)

    @Test fun `the age is for the year the birthday falls in`() =
        assertEquals("Ann turns 9 in 12 days", ann.countdown(newYearsEve))

    @Test fun `today and tomorrow are named`() {
        assertEquals("Ann turns 9 today", ann.countdown(LocalDate.of(2027, 1, 12)))
        assertEquals("Ann turns 9 tomorrow", ann.countdown(LocalDate.of(2027, 1, 11)))
        assertEquals(LocalDate.of(2028, 1, 12), ann.next(LocalDate.of(2027, 1, 13)))
    }

    @Test fun `no age without a year, or on the day of birth`() {
        assertEquals("Ann's birthday", ann.copy(year = null).title(newYearsEve))
        assertEquals("Ann's birthday", ann.title(LocalDate.of(2018, 1, 12)))
    }

    @Test fun `29 February is on the 28th in other years`() {
        val leap = Birthday("Bo", MonthDay.of(2, 29), 2020)
        assertEquals(LocalDate.of(2027, 2, 28), leap.next(newYearsEve))
        assertEquals(LocalDate.of(2028, 2, 29), leap.next(LocalDate.of(2028, 1, 1)))
    }

    @Test fun `people who share the next birthday are counted down together`() {
        val bo = ann.copy(name = "Bo")
        val later = Birthday("Cy", MonthDay.of(1, 20), 2015)
        assertEquals("Ann turns 9 in 12 days", Birthdays.soon(listOf(later, ann), newYearsEve))
        assertEquals("Ann and Bo: birthdays in 12 days", Birthdays.soon(listOf(later, ann, bo), newYearsEve))
        assertEquals("Ann and 2 others: birthdays tomorrow",
            Birthdays.soon(listOf(ann, bo, ann.copy(name = "Cy")), LocalDate.of(2027, 1, 11)))
    }

    @Test fun `the countdown covers the next 30 days but not today`() {
        assertEquals(null, Birthdays.soon(listOf(ann), LocalDate.of(2027, 1, 12)))
        assertEquals("Ann turns 9 in 30 days", Birthdays.soon(listOf(ann), LocalDate.of(2026, 12, 13)))
        assertEquals(null, Birthdays.soon(listOf(ann), LocalDate.of(2026, 12, 12)))
    }
}
