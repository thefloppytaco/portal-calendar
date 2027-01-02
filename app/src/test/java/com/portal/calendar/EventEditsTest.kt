package com.portal.calendar

import com.portal.calendar.EventEdits.Version
import com.portal.calendar.IcsText.Timing
import org.junit.Assert.assertEquals
import org.junit.Test

class EventEditsTest {
    private fun event(title: String, start: Long, recurring: Boolean = false) =
        EventInstance(start, start + 1, false, title, null, "Family", 0, "a", recurring)
    private fun version(title: String, start: Long) = Version(title, Timing(start, start + 1, false))

    @Test fun `a slow feed's old versions are shown as the new one`() {
        val old = listOf(version("Dentist", 3), version("Dentist", 4))
        for (start in listOf(3L, 4L))
            assertEquals(listOf(event("Dentist", 5)), EventEdits.swap(listOf(event("Dentist", start)), old, version("Dentist", 5)))
    }

    @Test fun `a change made elsewhere is shown as it is`() =
        assertEquals(listOf(event("Dentist", 9)),
            EventEdits.swap(listOf(event("Dentist", 9)), listOf(version("Dentist", 3)), version("Dentist", 4)))

    @Test fun `the swap ends once the feed has the new version`() {
        assertEquals(null, EventEdits.swap(listOf(event("Dentist", 4)), listOf(version("Dentist", 3)), version("Dentist", 4)))
        assertEquals(null, EventEdits.swap(listOf(event("Soccer", 9, true)), listOf(version("Football", 3)), version("Soccer", 3)))
    }

    @Test fun `in a series only the old name is swapped and times stay`() =
        assertEquals(listOf(event("Soccer", 3, true), event("Final", 10, true)),
            EventEdits.swap(listOf(event("Football", 3, true), event("Final", 10, true)),
                listOf(version("Football", 3)), version("Soccer", 3)))
}
