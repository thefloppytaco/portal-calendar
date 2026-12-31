package com.portal.calendar

import org.junit.Assert.assertEquals
import org.junit.Test

class KitchenTimerTest {
    private val t = KitchenTimer("1", "Pasta", end = 100_000)

    @Test fun `pausing keeps what is left, however long it lasts`() {
        val paused = t.toggled(now = 40_000)
        assertEquals(60_000, paused.remaining(now = 9_000_000))
        assertEquals(9_060_000, paused.toggled(now = 9_000_000).end)
    }

    @Test fun `pausing one that just finished doesn't silence it`() {
        assertEquals(t, t.toggled(now = 100_000))
    }

    @Test fun `timers ending together ring together, and a late one is dropped`() {
        val now = 10_000_000L
        val all = listOf(KitchenTimer("due", "", now), KitchenTimer("early alarm", "", now + 900),
            KitchenTimer("5 s later", "", now + 5_000), KitchenTimer("paused", "", 0, left = 60_000),
            KitchenTimer("9 min ago", "", now - 9 * 60_000), KitchenTimer("11 min ago", "", now - 11 * 60_000))
        assertEquals(listOf("due", "early alarm", "9 min ago", "11 min ago"), all.filter { it.finished(now) }.map { it.id })
        assertEquals(listOf("11 min ago"), all.filter { it.stale(now) }.map { it.id })
    }

    @Test fun `more time can be added while running or paused`() {
        assertEquals(120_000, t.longer(60_000).remaining(now = 40_000))
        assertEquals(120_000, t.toggled(40_000).longer(60_000).remaining(now = 0))
    }

    @Test fun `the clock rounds up and never goes below zero`() {
        assertEquals("1:00", KitchenTimer.clock(59_001))
        assertEquals("1:02:03", KitchenTimer.clock(3_723_000))
        assertEquals("0:00", KitchenTimer.clock(t.remaining(now = 200_000)))
    }
}
