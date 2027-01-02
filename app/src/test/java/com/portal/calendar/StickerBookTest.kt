package com.portal.calendar

import com.portal.calendar.StickerBook.NO_GEMS
import com.portal.calendar.StickerBook.Row
import com.portal.calendar.StickerBook.Score
import com.portal.calendar.StickerBook.pace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerBookTest {
    private fun task(id: String, done: Boolean, kind: String = "routine", part: String = "morning", who: String = "sam") =
        TaskHistory.Task(kind, id, id, "", who, "", done, 0, part)

    /** A job id with no gem in it on [date]. */
    private fun plain(date: String, skip: Int = 0) =
        generateSequence(0) { it + 1 }.map { "job$it" }.filter { StickerBook.gem(it, date) < 0 }.drop(skip).first()

    @Test fun `routines, chores and finished parts earn points`() {
        val a = plain("d"); val b = plain("d", 1); val c = plain("d", 2)
        fun points(vararg t: TaskHistory.Task) = StickerBook.day("d", t.toList()).sumOf { it.points }
        assertEquals(10, points(task(a, true), task(b, false)))
        assertEquals(40, points(task(a, true), task(b, true)))
        assertEquals(40, points(task(a, true, "chore"), task(b, false, part = "evening")))
        assertEquals(0, points(task(a, true, who = "")))
        assertEquals(listOf("sam" to 30, "zoe" to 0),
            StickerBook.day("d", listOf(task(a, true), task(c, false, who = "zoe"))).map { it.memberId to it.points })
    }

    @Test fun `each metal has eight stickers and a level is never skipped`() {
        assertEquals(125, pace(0).left)
        assertEquals(listOf(0, 0, 0, 0), pace(124).earned)
        assertEquals(listOf(1, 0, 0, 0), pace(125).earned)
        assertEquals(0 to 1, pace(999).level to pace(999).left)
        assertEquals(1, pace(1000).level)
        assertEquals(listOf(8, 0, 0, 0), pace(1000).earned)
        assertEquals(listOf(8, 8, 8, 7), pace(19_999).earned)
        assertEquals(listOf(8, 8, 8, 8), pace(20_000).earned)
        assertEquals(0 to 1f, pace(50_000).let { it.left to it.progress })
        for (p in 0..20_000) assertEquals("at $p", pace(p).earned.sum() + 1, pace(p + pace(p).left.coerceAtLeast(1)).earned.sum() + if (p < 20_000) 0 else 1)
    }

    @Test fun `each child gets all eight pictures of a metal`() {
        for (id in listOf("a", "b", "sam", "")) assertEquals((0..7).toSet(), (0..7).map { StickerBook.shape(id, it) }.toSet())
    }

    @Test fun `gems turn up as often as they say and the same job never changes`() {
        val n = 600_000
        val found = (0 until n).map { StickerBook.gem("job$it", "2027-01-02") }
        StickerBook.GEMS.forEachIndexed { i, g ->
            val want = n.toDouble() / g.odds
            assertEquals(g.name, want, found.count { it == i }.toDouble(), want * .15)
        }
        assertEquals(found[7], StickerBook.gem("job7", "2027-01-02"))
    }

    @Test fun `counting a day again changes nothing and old days keep their points`() {
        val gem = NO_GEMS.toMutableList().also { it[2] = 1 }
        val saved = listOf(Row("sam", "", 500, NO_GEMS), Row("sam", "2026-11-01", 90, gem), Row("sam", "2027-01-01", 40, NO_GEMS))
        val today = mapOf("2027-01-02" to listOf(Row("sam", "2027-01-02", 30, NO_GEMS)))
        val once = StickerBook.merge(saved, today, "2026-11-23")
        assertEquals(Score(660, gem), StickerBook.scores(once)["sam"])
        assertEquals(listOf("", "2027-01-01", "2027-01-02"), once.map { it.date })
        assertEquals(once, StickerBook.merge(once, today, "2026-11-23"))
        // Unticked again, and a day from before the cutoff that turns up late.
        val undone = StickerBook.merge(once, mapOf("2027-01-02" to listOf(Row("sam", "2027-01-02", 0, NO_GEMS)),
            "2026-11-01" to listOf(Row("sam", "2026-11-01", 90, gem))), "2026-11-23")
        assertEquals(Score(630, gem), StickerBook.scores(undone)["sam"])
        // Much later everything is one row.
        assertEquals(listOf(Row("sam", "", 660, gem)), StickerBook.merge(once, emptyMap(), "2028-01-01"))
    }

    @Test fun `a tick wins a sticker, a level or a gem`() {
        val gem = NO_GEMS.toMutableList().also { it[5] = 1 }
        fun win(a: Int, b: Int, g: List<Int> = NO_GEMS) = StickerBook.win(Score(a), Score(b, g), false)
        assertEquals(listOf(-1, -1, -1, -1), win(10, 20).let { listOf(it.gem, it.level, it.metal, it.sticker) })
        assertEquals(listOf(-1, 0, 1), win(240, 250).let { listOf(it.level, it.metal, it.sticker) })
        assertEquals(listOf(1, 0, 7), win(990, 1000).let { listOf(it.level, it.metal, it.sticker) })
        assertEquals(5, win(10, 20, gem).gem)
        assertEquals(38, StickerBook.TOTAL)
        assertEquals(10, StickerBook.found(Score(1250, gem)))
    }

    @Test fun `jobs land in the part of the day their time falls in`() {
        assertEquals(listOf("morning", "afternoon", "evening", "anytime"), listOf("07:30", "12:00", "17:00", "").map(DayParts::at))
        assertEquals("afternoon", DayParts.ofRoutine("fixed", "16:00"))
        assertEquals("evening", DayParts.ofRoutine("evening", ""))
        assertEquals("evening", DayParts.ofChore("", "18:00"))
        assertEquals(listOf("morning", "afternoon", "anytime", "evening"), DayParts.order("afternoon"))
        assertTrue(DayParts.order("morning").size == 4)
    }
}
