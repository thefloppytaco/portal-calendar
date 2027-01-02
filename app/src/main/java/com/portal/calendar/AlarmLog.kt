package com.portal.calendar

import android.content.Context
import com.portal.calendar.EventAlarmPlan.Item
import org.json.JSONArray
import org.json.JSONObject

/**
 * What was due to ring, and what really happened, for the last two weeks and up to the end of tomorrow.
 * Everything planned is written down before its time, so an alarm that never rang leaves a trace.
 * Test alarms and kitchen timers aren't logged. Kept on this Portal only.
 */
object AlarmLog {
    private const val FILE = "alarm_log.json"
    private const val DAY = 24 * 60 * 60_000L

    /** Times are 0 until they happen. [off] is when it stopped being needed; [how] is what ended the ringing. */
    data class Entry(val at: Long, val kind: String, val title: String, val snoozed: Boolean = false,
                     val rang: Long = 0, val ended: Long = 0, val how: String = "", val off: Long = 0) {
        /** The same alarm, whoever is left to do it. */
        val key get() = listOf(at, kind, snoozed,
            if (kind == EventAlarmPlan.Kind.CALENDAR.name) title else title.substringBeforeLast(EventAlarmPlan.NAMES))

        fun json(): JSONObject = JSONObject().put("at", at).put("kind", kind).put("title", title).put("snoozed", snoozed)
            .put("rang", rang).put("ended", ended).put("how", how).put("off", off)

        companion object {
            fun of(o: JSONObject) = Entry(o.optLong("at"), o.optString("kind"), o.optString("title"), o.optBoolean("snoozed"),
                o.optLong("rang"), o.optLong("ended"), o.optString("how"), o.optLong("off"))
        }
    }

    enum class State { WAITING, RINGING, RANG, OFF, SILENT }

    /**
     * The log with the plan as it is [now]: [items] later than [after] and up to [until] are due, and
     * anything else still to come isn't needed any more. What already happened is never changed.
     */
    fun plan(log: List<Entry>, items: List<Item>, after: Long, until: Long, now: Long): List<Entry> {
        val due = items.filter { it.at in (after + 1)..until }
            .map { Entry(it.at, it.due.kind.name, it.due.title, snoozed = it.at != it.due.from) }.associateBy { it.key }
        val known = log.map { it.key }.toSet()
        return log.map { e ->
            val planned = due[e.key]
            when {
                e.rang != 0L -> e
                planned != null -> e.copy(title = planned.title, off = 0)
                e.at > now && e.off == 0L -> e.copy(off = now)
                else -> e
            }
        } + due.filterKeys { it !in known }.values
    }

    /** Marks everything due at [at] as ringing. Something still marked so, when nothing was [ringing], was cut off. */
    fun rang(log: List<Entry>, at: Long, ringing: Boolean, now: Long): List<Entry> = log.map { e ->
        when {
            e.at == at && e.rang == 0L && e.off == 0L -> e.copy(rang = now)
            !ringing && e.rang != 0L && e.how.isEmpty() -> e.copy(how = "cut")
            else -> e
        }
    }

    fun ended(log: List<Entry>, how: String, now: Long): List<Entry> =
        log.map { if (it.rang != 0L && it.how.isEmpty()) it.copy(ended = now, how = how) else it }

    fun state(e: Entry, ringing: Boolean, now: Long): State = when {
        e.rang != 0L -> if (ringing && e.how.isEmpty()) State.RINGING else State.RANG
        e.off != 0L -> State.OFF
        e.at > now - EventAlarmPlan.GRACE_MS -> State.WAITING
        else -> State.SILENT
    }

    fun plan(ctx: Context, items: List<Item>, after: Long, now: Long) {
        val until = EventAlarmPlan.daily(now) { 0 }[2].timeInMillis - 1 // the end of tomorrow
        change(ctx) { log -> plan(log.filter { it.at > now - 14 * DAY }, items, after, until, now) }
    }

    fun rang(ctx: Context, at: Long, ringing: Boolean) = change(ctx) { rang(it, at, ringing, System.currentTimeMillis()) }

    fun ended(ctx: Context, how: String) = change(ctx) { ended(it, how, System.currentTimeMillis()) }

    private fun read(ctx: Context) = Data.readArray(ctx, FILE).objects().map(Entry::of)

    private fun change(ctx: Context, to: (List<Entry>) -> List<Entry>) = synchronized(Data) {
        val before = read(ctx)
        val after = to(before)
        if (after != before) Data.writeArray(ctx, FILE, JSONArray(after.map { it.json() }))
    }

    fun json(ctx: Context): String {
        val now = System.currentTimeMillis()
        return JSONObject().put("enabled", EventAlarm.isEnabled(ctx)).put("entries", JSONArray(read(ctx).sortedBy { it.at }
            .map { it.json().put("state", state(it, EventAlarmService.ringing, now).name) })).toString()
    }
}
