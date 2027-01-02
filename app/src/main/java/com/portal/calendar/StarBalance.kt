package com.portal.calendar

/** How many stars each person can still spend. Pure logic, so it is unit-tested without Android. */
object StarBalance {
    const val PENDING = "pending"
    const val APPROVED = "approved"
    const val DECLINED = "declined"

    /** Stars asked for by [memberId]; a pending request holds its stars, a declined one frees them. */
    data class Spend(val memberId: String, val cost: Int, val status: String)

    /**
     * [banked] is the running total for chores (and spending) old enough to have left the
     * logs, [earned] one member id per logged star.
     */
    fun of(banked: Map<String, Int>, earned: List<String>, spends: List<Spend>): Map<String, Int> {
        val out = HashMap(banked)
        for (m in earned) if (m.isNotEmpty()) out[m] = (out[m] ?: 0) + 1
        for (s in spends) if (s.status != DECLINED) out[s.memberId] = (out[s.memberId] ?: 0) - s.cost
        return out
    }
}
