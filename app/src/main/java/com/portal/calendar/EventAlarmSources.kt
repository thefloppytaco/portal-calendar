package com.portal.calendar

import android.content.Context
import com.portal.calendar.EventAlarmPlan.Due
import com.portal.calendar.EventAlarmPlan.Item
import com.portal.calendar.EventAlarmPlan.Kind
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Everything that could ring from [now] on: what the family has planned, as [settings] allow. */
class EventAlarmSources(private val ctx: Context, private val settings: EventAlarmSettings, private val now: Long) {
    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val names = Members.all(ctx).associate { it.id to it.name }

    fun items(events: List<EventInstance>): List<Item> =
        EventAlarmPlan.events(events, settings.offCalendars) + chores() + routines()

    private fun chores(): List<Item> {
        if (!settings.chores || !settings.choresTab(ctx)) return emptyList()
        return tasks(Chores.statusJson(ctx), "chores", Chores::isDueOn).flatMap { chore ->
            rings(Kind.CHORE, chore.json.optString("title"), listOf(chore)) { edge, _ ->
                chore.json.optString("alarm$edge")
            }
        }
    }

    /** One ring for a whole part of the day, not one per item. */
    private fun routines(): List<Item> {
        if (!settings.routines || !settings.routinesTab(ctx)) return emptyList()
        val all = tasks(Routines.statusJson(ctx), "items", Routines::isDueOn)
        return EventAlarmSettings.SECTIONS.flatMap { section ->
            rings(Kind.ROUTINE, "$section routine", all.filter { it.json.optString("section") == section }) { edge, weekday ->
                settings.time(section + edge, weekday)
            }
        } + fixedRoutines(all.filter { it.json.optString("section") == Routines.FIXED })
    }

    /** These ring at their own start time only, once for everyone who has the same one. */
    private fun fixedRoutines(tasks: List<Task>): List<Item> =
        tasks.groupBy { t -> listOf("title", "start", "end").map { t.json.optString(it) } }.flatMap { (key, same) ->
            val (title, start, end) = key
            rings(Kind.ROUTINE, "$title (until ${Routines.clock(ctx, end)})", same) { edge, _ -> if (edge == "Start") start else "" }
        }

    /** Rings for [name] at its start and end times, on each day any of [tasks] is still to do. */
    private fun rings(kind: Kind, name: String, tasks: List<Task>, time: (edge: String, weekday: Int) -> String): List<Item> =
        EDGES.flatMap { (edge, label) ->
            EventAlarmPlan.daily(now) { EventAlarmPlan.minutes(time(edge, it)) }.mapNotNull { day ->
                val left = tasks.filter { it.isDue(day) }
                if (left.isEmpty()) return@mapNotNull null
                val who = left.mapNotNull { names[it.json.optString("memberId")] }.distinct()
                val suffix = if (who.isEmpty()) "" else " · " + who.joinToString(", ")
                Item(day.timeInMillis, Due(kind, "$label: $name$suffix"))
            }
        }

    /** A chore or routine item, which share a shape. */
    private inner class Task(val json: JSONObject, val doneToday: Boolean,
                             val dueOn: (JSONObject, String, Int) -> Boolean) {
        fun isDue(day: Calendar): Boolean {
            val date = dayFmt.format(day.time)
            if (doneToday && date == dayFmt.format(now)) return false
            return dueOn(json, date, day.get(Calendar.DAY_OF_WEEK))
        }
    }

    /** The [key] entries of a chores or routines status, minus members switched off. */
    private fun tasks(status: String, key: String, dueOn: (JSONObject, String, Int) -> Boolean): List<Task> {
        val o = JSONObject(status)
        val done = o.getJSONArray("doneToday").strings()
        val all = o.getJSONArray(key)
        return (0 until all.length()).map { all.getJSONObject(it) }
            .filter { it.optString("memberId") !in settings.offMembers }
            .map { Task(it, it.optString("id") in done, dueOn) }
    }

    private companion object {
        /** Suffix of the stored time, and how the alarm screen says it. */
        val EDGES = listOf("Start" to "Start", "End" to "Finish")
    }
}
