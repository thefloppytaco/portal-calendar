package com.portal.calendar

import org.junit.Assert.assertThrows
import org.junit.Test

class RoutineTimeTest {
    @Test fun `a fixed time needs a start and a later end`() {
        Routines.checkRange("16:00", "17:30")
        for ((start, end) in listOf("" to "", "16:00" to "", "16:00" to "25:00", "16:00" to "16:00", "22:00" to "06:00"))
            assertThrows("$start-$end", IllegalArgumentException::class.java) { Routines.checkRange(start, end) }
    }
}
