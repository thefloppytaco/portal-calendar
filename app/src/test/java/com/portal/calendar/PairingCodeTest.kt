package com.portal.calendar

import org.junit.Assert.*
import org.junit.Test

class PairingCodeTest {
    private var now = 1_000L
    private val pc = PairingCode { now }

    @Test fun acceptsTheShownCodeWithOrWithoutSpaces() {
        val c = pc.current()
        assertEquals(PairingCode.DIGITS, c.length)
        assertTrue(pc.accepts(c))
        assertTrue(pc.accepts(c.chunked(4).joinToString(" ")))
    }

    @Test fun nothingIsAcceptedBeforeACodeIsShown() {
        assertFalse(pc.accepts(""))
        assertFalse(pc.accepts("00000000"))
    }

    @Test fun codeExpires() {
        val c = pc.current()
        now += PairingCode.LIFE_MS + 1
        assertFalse(pc.accepts(c))
    }

    @Test fun codeIsStableWhileFreshAndReplacedNearTheEnd() {
        val c = pc.current()
        now += 60_000; assertEquals(c, pc.current())
        now += PairingCode.LIFE_MS - 90_000
        pc.current()
        now += 60_000 // the old one would have expired by now
        assertTrue(pc.accepts(pc.current()))
    }

    @Test fun guessingKillsTheCode() {
        val c = pc.current()
        val bad = if (c == "11111111") "22222222" else "11111111"
        repeat(PairingCode.MAX_WRONG) { assertFalse(pc.accepts(bad)) }
        assertFalse(pc.accepts(c))
    }

    @Test fun tokensAreLongRandomAndHashed() {
        val t = PairingCode.newToken()
        assertEquals(64, t.length)
        assertNotEquals(t, PairingCode.newToken())
        assertNotEquals(t, PairingCode.hash(t))
        assertEquals(PairingCode.hash(t), PairingCode.hash(t))
    }
}
