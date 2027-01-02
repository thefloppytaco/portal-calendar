package com.portal.calendar

import java.util.UUID

/**
 * Points, levels and stickers for kids. Points add up from ticked jobs and are never spent, so a
 * level once reached stays. Pure logic, so it is unit-tested without Android; [Stickers] stores it.
 *
 * Everything follows from what was ticked off on a day, so ticking a job again can't earn twice
 * and every Portal in sync gets the same answer.
 */
object StickerBook {
    const val ROUTINE = 10
    const val CHORE = 20
    /** For finishing everything in one part of the day. */
    const val PART_DONE = 20

    /** Stickers per metal, spread evenly over its points. At about 110 points a day all four take 6 months. */
    const val PER_LEVEL = 8

    data class Level(val name: String, val from: Int, val to: Int) {
        val step get() = (to - from) / PER_LEVEL
    }

    val LEVELS = listOf(Level("Bronze", 0, 1000), Level("Silver", 1000, 3000),
        Level("Gold", 3000, 8000), Level("Platinum", 8000, 20000))

    /** One job in [odds] has one. */
    data class Gem(val name: String, val odds: Int)

    val GEMS = listOf(Gem("Amethyst", 60), Gem("Topaz", 100), Gem("Emerald", 200),
        Gem("Sapphire", 350), Gem("Ruby", 600), Gem("Diamond", 1200))

    val TOTAL = LEVELS.size * PER_LEVEL + GEMS.size

    /** What [memberId] earned on [date], or in all the days too old to list when it is "". [gems] counts each kind. */
    data class Row(val memberId: String, val date: String, val points: Int, val gems: List<Int>)

    data class Score(val points: Int = 0, val gems: List<Int> = NO_GEMS)

    val NO_GEMS = GEMS.map { 0 }

    /** Where a score stands: [earned] stickers of each metal, and how far it is to the next. */
    data class Pace(val level: Int, val earned: List<Int>, val left: Int, val progress: Float)

    fun pace(points: Int): Pace {
        val earned = LEVELS.map { ((points - it.from) / it.step).coerceIn(0, PER_LEVEL) }
        val level = LEVELS.indexOfLast { points >= it.from }.coerceAtLeast(0)
        val l = LEVELS[level]
        if (points >= l.to) return Pace(level, earned, 0, 1f)
        val into = (points - l.from).coerceAtLeast(0) % l.step
        return Pace(level, earned, l.step - into, into / l.step.toFloat())
    }

    /** Which picture a metal's [n]th sticker has. The order differs between children but never changes. */
    fun shape(memberId: String, n: Int) = (n * 3 + (memberId.hashCode() and 7)) % PER_LEVEL

    /** The gem hidden in a job on a day, or -1. Fixed by the job and the day, so it can't be tried for again. */
    fun gem(taskId: String, date: String): Int {
        val bits = UUID.nameUUIDFromBytes("$date|$taskId".toByteArray()).mostSignificantBits ushr 16
        var roll = bits / (1L shl 48).toDouble()
        for ((n, g) in GEMS.withIndex()) {
            roll -= 1.0 / g.odds
            if (roll < 0) return n
        }
        return -1
    }

    /** What everyone earned on [date]. Jobs that belong to nobody in particular earn nothing. */
    fun day(date: String, tasks: List<TaskHistory.Task>): List<Row> =
        tasks.filter { it.memberId.isNotEmpty() }.groupBy { it.memberId }.map { (member, mine) ->
            val done = mine.filter { it.done }
            val gems = done.map { gem(it.id, date) }
            Row(member, date,
                done.sumOf { if (it.kind == "chore") CHORE else ROUTINE } +
                    mine.groupBy { it.part }.values.count { part -> part.all { it.done } } * PART_DONE,
                GEMS.indices.map { n -> gems.count { it == n } })
        }

    /**
     * [saved] with the rows for [days] replaced, where each date has everything that was due.
     * Days before [cutoff] are final, so they are added into one row per person.
     */
    fun merge(saved: List<Row>, days: Map<String, List<Row>>, cutoff: String): List<Row> {
        val fresh = days.filterKeys { it >= cutoff }
        val (old, recent) = saved.partition { it.date < cutoff } // "" sorts first
        return old.groupBy { it.memberId }.map { (member, rows) -> total(rows).let { Row(member, "", it.points, it.gems) } } +
            (recent.filter { it.date !in fresh } + fresh.values.flatten().filter { it.points > 0 })
                .sortedWith(compareBy({ it.date }, { it.memberId }))
    }

    fun scores(rows: List<Row>): Map<String, Score> = rows.groupBy { it.memberId }.mapValues { total(it.value) }

    private fun total(rows: List<Row>) =
        Score(rows.sumOf { it.points }, GEMS.indices.map { n -> rows.sumOf { it.gems.getOrElse(n) { 0 } } })

    /** What a tick just won, if anything: a gem beats a level, and a level beats a sticker. */
    data class Win(val points: Int, val gem: Int, val level: Int, val metal: Int, val sticker: Int, val partDone: Boolean)

    fun win(before: Score, after: Score, partDone: Boolean): Win {
        val was = pace(before.points)
        val now = pace(after.points)
        val metal = LEVELS.indices.lastOrNull { now.earned[it] > was.earned[it] } ?: -1
        return Win(after.points - before.points, GEMS.indices.lastOrNull { after.gems[it] > before.gems[it] } ?: -1,
            if (now.level > was.level) now.level else -1, metal, if (metal < 0) -1 else now.earned[metal] - 1, partDone)
    }

    fun found(score: Score) = pace(score.points).earned.sum() + score.gems.count { it > 0 }
}

/** The parts a day is split into for kids. */
object DayParts {
    const val ANYTIME = "anytime"
    val TIMED = listOf("morning", "afternoon", "evening")

    /** The part an "HH:mm" time falls in, or "anytime" for none. */
    fun at(time: String): String = when (val m = EventAlarmPlan.minutes(time)) {
        null -> ANYTIME
        else -> TIMED[if (m < 12 * 60) 0 else if (m < 17 * 60) 1 else 2]
    }

    fun ofRoutine(section: String, start: String) =
        if (section == Routines.FIXED) at(start) else if (section in TIMED) section else ANYTIME

    fun ofChore(start: String, end: String) = at(start.ifEmpty { end })

    /** The order to show them in: anytime jobs come straight after what's due now. */
    fun order(now: String): List<String> = TIMED.flatMap { if (it == now) listOf(it, ANYTIME) else listOf(it) }
}
