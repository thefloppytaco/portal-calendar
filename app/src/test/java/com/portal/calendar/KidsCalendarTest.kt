package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class KidsCalendarTest {
    private val names = listOf("Ann", "Bo", "José María")
    private fun whose(title: String, calendar: String = "Family") = KidsCalendar.whose(title, calendar, names)

    @Test fun `an event belongs to whoever it mentions`() {
        assertEquals(listOf(0), whose("Ann's dentist"))
        assertEquals(listOf(0, 1), whose("Swimming: bo and ANN"))
        assertEquals(listOf(2), whose("Piano (josé maría)"))
        assertEquals(emptyList<Int>(), whose("Annual boat show"))
        assertEquals(emptyList<Int>(), whose("Dinner"))
    }

    @Test fun `otherwise to the person its calendar is named after`() {
        assertEquals(listOf(1), whose("Dentist", " bo "))
        assertEquals(listOf(0), whose("Ann's party", "Bo"))
        assertEquals(emptyList<Int>(), KidsCalendar.whose("Dentist", "", listOf("")))
    }

    @Test fun `weeks start on the chosen day`() {
        val saturday = LocalDate.of(2027, 1, 2)
        assertEquals(LocalDate.of(2026, 12, 28), KidsPage.weekStart(saturday, 2))
        assertEquals(LocalDate.of(2026, 12, 27), KidsPage.weekStart(saturday, 1))
        assertEquals(saturday, KidsPage.weekStart(saturday, 7))
    }
}
