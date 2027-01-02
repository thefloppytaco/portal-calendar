package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * What each person had to do on each recent day, and when it was ticked off, so parents can see
 * what was late or missed. Today's record is brought up to date whenever something changes and
 * then simply stays, so changing or deleting a chore doesn't rewrite the days before.
 */
object TaskHistory {
    const val FILE = "task_history.json"
    private const val KEEP_DAYS = 30L

    /** [by] is the "HH:mm" it should be finished, or "". [at] is 0 if it was ticked before times were kept. [part] is from [DayParts]. */
    data class Task(val kind: String, val id: String, val title: String, val icon: String, val memberId: String,
                    val by: String, val done: Boolean, val at: Long, val part: String = "") {
        fun json(): JSONObject = JSONObject().put("kind", kind).put("id", id).put("title", title).put("icon", icon)
            .put("memberId", memberId).put("by", by).put("done", done).put("at", at).put("part", part)

        companion object {
            fun of(o: JSONObject) = Task(o.optString("kind"), o.optString("id"), o.optString("title"), o.optString("icon"),
                o.optString("memberId"), o.optString("by"), o.optBoolean("done"), o.optLong("at"), o.optString("part"))
        }
    }

    enum class State { TODO, OVERDUE, MISSED, DONE, LATE }

    /** How [task] went, and how many minutes late if it was ticked off after its time. */
    fun state(task: Task, date: LocalDate, now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<State, Long> {
        val by = EventAlarmPlan.minutes(task.by)
            ?.let { date.atTime(LocalTime.of(it / 60, it % 60)).atZone(zone).toInstant().toEpochMilli() }
        return when {
            task.done -> {
                val late = if (by == null || task.at == 0L) 0 else (task.at - by) / 60_000
                if (late > 0) State.LATE to late else State.DONE to 0L
            }
            date.atStartOfDay(zone).plusDays(1).toInstant().toEpochMilli() <= now -> State.MISSED to 0L
            by != null && by < now -> State.OVERDUE to 0L
            else -> State.TODO to 0L
        }
    }

    /** The day's record again: [now] as it stands, and anything finished earlier that has been removed since. */
    fun merge(before: List<Task>, now: List<Task>): List<Task> {
        val ids = now.map { it.id }.toSet()
        return now + before.filter { it.done && it.id !in ids }
    }

    /** Brings today up to date, and fills in days the Portal was off or asleep. */
    fun note(ctx: Context): JSONArray = synchronized(Data) {
        val days = Data.readArray(ctx, FILE)
        val before = days.toString()
        val today = LocalDate.now()
        val kept = days.objects().filter { it.optString("date") > "${today.minusDays(KEEP_DAYS)}" && it.optString("date") <= "$today" }
        while (days.length() > 0) days.remove(0)
        kept.forEach { days.put(it) }
        var date = kept.lastOrNull()?.let { LocalDate.parse(it.getString("date")) } ?: today
        val chores = Chores.statusJson(ctx)
        val routines = Routines.statusJson(ctx)
        while (date <= today) {
            val day = days.objects().find { it.optString("date") == "$date" }
                ?: JSONObject().put("date", "$date").also { days.put(it) }
            // A day already over is only completed from the ticks, as what was due may have changed since.
            val earlier = day.optJSONArray("tasks")?.objects()?.map(Task::of)
            val due = due(ctx, date, chores, routines)
            val tasks = if (earlier != null && date < today) {
                val ticked = due.filter { it.done }.associateBy { it.id }
                earlier.map { t -> ticked[t.id]?.let { t.copy(done = true, at = it.at) } ?: t }
            } else merge(earlier.orEmpty(), due)
            day.put("tasks", JSONArray(tasks.map { it.json() }))
            date = date.plusDays(1)
        }
        if (days.toString() != before) Data.writeArray(ctx, FILE, days)
        days
    }

    private fun due(ctx: Context, date: LocalDate, chores: String, routines: String): List<Task> {
        val weekday = date.dayOfWeek.value % 7 + 1
        val settings = EventAlarmSettings.load(ctx)
        val whose = Chores.turnResolver(ctx)
        val choreTicks = Chores.ticks(ctx, "$date")
        val routineTicks = Routines.ticks(ctx, "$date")
        fun task(kind: String, o: JSONObject, member: String, by: String, part: String, ticks: Map<String, Long>): Task {
            val id = o.optString("id")
            return Task(kind, id, o.optString("title"), o.optString("icon"), member, by, id in ticks, ticks[id] ?: 0, part)
        }
        return (if (settings.choresTab(ctx)) JSONObject(chores).getJSONArray("chores").objects() else emptyList())
            .filter { Chores.isDueOn(it, "$date", weekday) }
            .map { task("chore", it, whose(it, "$date"), it.optString("alarmEnd"),
                DayParts.ofChore(it.optString("alarmStart"), it.optString("alarmEnd")), choreTicks) } +
            (if (settings.routinesTab(ctx)) JSONObject(routines).getJSONArray("items").objects() else emptyList())
                .filter { Routines.isDueOn(it, "$date", weekday) }
                .map {
                    val section = it.optString("section")
                    task("routine", it, it.optString("memberId"), when {
                        section == Routines.FIXED -> it.optString("end")
                        // The times only mean something to a family that uses them.
                        settings.routines && section in EventAlarmSettings.SECTIONS -> settings.time(section + "End", weekday)
                        else -> ""
                    }, DayParts.ofRoutine(section, it.optString("start")), routineTicks)
                }
    }

    fun json(ctx: Context): String {
        val now = System.currentTimeMillis()
        val days = note(ctx).objects().map { day ->
            val date = LocalDate.parse(day.getString("date"))
            JSONObject().put("date", "$date").put("tasks", JSONArray(day.getJSONArray("tasks").objects().map(Task::of).map {
                val (state, late) = state(it, date, now)
                it.json().put("state", state.name).put("lateMinutes", late)
            }))
        }
        return JSONObject().put("days", JSONArray(days)).put("members", JSONArray(Members.publicJson(ctx))).toString()
    }
}
