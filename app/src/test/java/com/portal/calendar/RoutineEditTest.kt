package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Test

class RoutineEditTest {
    private fun share(vararg people: String) = Routines.share("1", "ann", people.toList(), mapOf("bo" to "2"))

    @Test fun `one person changes only their own`() = assertEquals(mapOf("ann" to "1"), share("ann"))

    @Test fun `others get a new one, or theirs changed if they have it`() =
        assertEquals(mapOf("cy" to null, "bo" to "2", "ann" to "1"), share("cy", "bo", "ann"))

    @Test fun `it can move to someone else`() = assertEquals(mapOf("cy" to "1"), share("cy"))
}
