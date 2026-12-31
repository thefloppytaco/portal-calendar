package com.portal.calendar

import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val h = 3_600_000L
    private val key = BackupCrypto.newKey("correct horse", iterations = 1000)

    private fun fails(part: String, f: () -> Unit) {
        try { f() } catch (e: IllegalArgumentException) { assertTrue(e.message, part in e.message!!); return }
        fail("expected an error about '$part'")
    }

    @Test fun roundTripsUnicode() {
        val text = "PORTALHUB1:héllo ⭐ " + "x".repeat(20_000)
        assertEquals(text, BackupCrypto.open(BackupCrypto.seal(text, key), "correct horse"))
    }

    @Test fun sameTextNeverLooksTheSame() =
        assertNotEquals(BackupCrypto.seal("a", key), BackupCrypto.seal("a", key))

    @Test fun wrongPasswordAndDamageAreCaught() {
        val s = BackupCrypto.seal("secret", key)
        assertFalse("secret" in s)
        fails("wrong password") { BackupCrypto.open(s, "wrong horse") }
        val p = s.split(":").toMutableList()
        p[4] = (if (p[4][0] == 'A') "B" else "A") + p[4].drop(1)
        fails("wrong password") { BackupCrypto.open(p.joinToString(":"), "correct horse") }
        fails("damaged") { BackupCrypto.open(s.replaceFirst("1000", "999999999"), "correct horse") }
        fails("enter the password") { BackupCrypto.open(s, "") }
        fails("isn't an encrypted") { BackupCrypto.open("PORTALHUB1:abc", "correct horse") }
    }

    @Test fun runsAtNightWhenDue() {
        val day = BackupPlan.every("daily"); val now = 1000 * h
        assertTrue(BackupPlan.due(now, 3, now - 24 * h, day))
        assertFalse(BackupPlan.due(now, 4, now - 1 * h, day))   // already ran tonight
        assertFalse(BackupPlan.due(now, 14, now - 24 * h, day)) // waits for the night
        assertTrue(BackupPlan.due(now, 14, now - 31 * h, day))  // Portal was off all night
        assertFalse(BackupPlan.due(now, 3, 0, BackupPlan.every("off")))
        assertFalse(BackupPlan.due(now, 3, now - 48 * h, BackupPlan.every("weekly")))
        assertTrue(BackupPlan.due(now, 14, now + 50 * h, day))  // clock had been wrong
    }

    @Test fun warnsAfterTwoMissedRuns() {
        val day = BackupPlan.every("daily"); val now = 1000 * h
        assertFalse(BackupPlan.overdue(now, now - 47 * h, day))
        assertTrue(BackupPlan.overdue(now, now - 49 * h, day))
        assertFalse(BackupPlan.overdue(now, 0, 0))
    }

    @Test fun keepsTheNewestCopies() {
        assertEquals(emptyList<String>(), BackupPlan.expired((1..7).map { "$it" }))
        assertEquals(listOf("8", "9"), BackupPlan.expired((1..9).map { "$it" }))
    }
}
