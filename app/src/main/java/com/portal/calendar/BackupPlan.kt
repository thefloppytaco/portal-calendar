package com.portal.calendar

/** When a backup should run, and which old copies to let go. No Android in here, so it's testable. */
object BackupPlan {
    private const val HOUR = 3_600_000L
    const val KEEP = 7

    fun every(name: String): Long = when (name) {
        "daily" -> 24 * HOUR
        "weekly" -> 7 * 24 * HOUR
        else -> 0
    }

    /** Runs in the small hours, or at any hour once a backup is well overdue. */
    fun due(now: Long, hourOfDay: Int, lastOk: Long, every: Long): Boolean {
        if (every <= 0) return false
        val age = now - lastOk
        if (age < 0) return true // the clock was wrong last time
        return if (hourOfDay in 2..5) age >= every - 6 * HOUR else age >= every + 6 * HOUR
    }

    /** Two missed runs: time to tell someone. */
    fun overdue(now: Long, since: Long, every: Long): Boolean = every > 0 && now - since > 2 * every

    /** Ids to delete, given this Portal's copies newest first. */
    fun expired(newestFirst: List<String>): List<String> = newestFirst.drop(KEEP)
}
