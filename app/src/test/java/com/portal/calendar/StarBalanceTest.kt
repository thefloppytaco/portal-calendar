package com.portal.calendar

import com.portal.calendar.StarBalance.Spend
import org.junit.Assert.assertEquals
import org.junit.Test

class StarBalanceTest {
    @Test fun `banked and logged stars add up per person`() =
        assertEquals(mapOf("a" to 12, "b" to 1), StarBalance.of(mapOf("a" to 10), listOf("a", "a", "b", ""), emptyList()))

    @Test fun `approved and waiting requests are taken off, declined ones are not`() {
        val spends = listOf(Spend("a", 3, StarBalance.APPROVED), Spend("a", 2, StarBalance.PENDING), Spend("a", 5, StarBalance.DECLINED))
        assertEquals(5, StarBalance.of(mapOf("a" to 10), emptyList(), spends)["a"])
    }

    @Test fun `unticking a chore after spending can leave a debt`() =
        assertEquals(-2, StarBalance.of(emptyMap(), listOf("a"), listOf(Spend("a", 3, StarBalance.APPROVED)))["a"])
}
