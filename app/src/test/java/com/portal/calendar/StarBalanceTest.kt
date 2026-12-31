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

    @Test fun `moving old entries to the bank keeps the balance`() {
        val oldSpends = listOf(Spend("a", 2, StarBalance.APPROVED), Spend("a", 9, StarBalance.DECLINED))
        val newSpends = listOf(Spend("a", 1, StarBalance.PENDING))
        val bank = StarBalance.of(emptyMap(), listOf("a", "a", "a", "b"), oldSpends)
        assertEquals(mapOf("a" to 1, "b" to 1), bank)
        assertEquals(StarBalance.of(emptyMap(), listOf("a", "a", "a", "b", "a"), oldSpends + newSpends),
            StarBalance.of(bank, listOf("a"), newSpends))
    }

    @Test fun `unticking a chore after spending can leave a debt`() =
        assertEquals(-2, StarBalance.of(emptyMap(), listOf("a"), listOf(Spend("a", 3, StarBalance.APPROVED)))["a"])
}
