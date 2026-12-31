package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the alarm rings for and for how long. Every calendar rings unless switched off;
 * chores and routines are opt-in. Members apply to chores and routines only, because a
 * calendar isn't tied to a member. Stored as one JSON pref, per Portal.
 */
class EventAlarmSettings private constructor(private val o: JSONObject) {
    /** Minutes before the alarm stops by itself; 0 = never. */
    val maxMinutes get() = o.optInt("maxMinutes", 0)
    /** Minutes before an event to ring; 0 = when it starts. */
    val leads get() = o.optJSONArray("leads")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } ?: setOf(0)
    val snoozeMinutes get() = o.optInt("snoozeMinutes", 5)
    val chores get() = o.optBoolean("chores")
    val routines get() = o.optBoolean("routines")
    val offCalendars get() = o.optJSONArray("offCalendars")?.strings().orEmpty()
    val offMembers get() = o.optJSONArray("offMembers")?.strings().orEmpty()

    /** [key] is a section plus "Start" or "End"; empty means no ring. */
    fun time(key: String): String = o.optString(key, DEFAULT_TIMES.getValue(key))

    /** The time on a Calendar.DAY_OF_WEEK: its own if it has one, even an empty one. */
    fun time(key: String, weekday: Int): String =
        byDay.optJSONObject("$weekday")?.takeIf { it.has(key) }?.getString(key) ?: time(key)

    /** Weekday to the times that differ from every day's. */
    private val byDay get() = o.optJSONObject("byDay") ?: JSONObject()

    // A tab hidden from the board doesn't ring either.
    fun choresTab(ctx: Context) = ConfigStore(ctx).featureEnabled("chores")
    fun routinesTab(ctx: Context) = ConfigStore(ctx).featureEnabled("routines", default = false)

    /** For the setup page: the choices, with every calendar and member listed. */
    fun json(ctx: Context): JSONObject {
        fun choice(id: String, name: String, off: Set<String>) =
            JSONObject().put("id", id).put("name", name).put("on", id !in off)
        val calendars = ConfigStore(ctx).feeds().filter { it.kind != "inbox" }.map { it.name }.distinct()
        val out = JSONObject()
            .put("maxMinutes", maxMinutes)
            .put("leads", JSONArray(leads)).put("snoozeMinutes", snoozeMinutes)
            .put("chores", chores).put("choresTab", choresTab(ctx))
            .put("routines", routines).put("routinesTab", routinesTab(ctx))
            .put("calendars", JSONArray(calendars.map { choice(it, it, offCalendars) }))
            .put("members", JSONArray(Members.all(ctx).map { choice(it.id, it.name, offMembers) }))
        for (k in DEFAULT_TIMES.keys) out.put(k, time(k))
        out.put("byDay", byDay)
        return out
    }

    companion object {
        private const val PREF = "event_alarm_settings"
        val SECTIONS = listOf("morning", "afternoon", "evening")
        private val DEFAULT_TIMES = mapOf(
            "morningStart" to "07:00", "morningEnd" to "07:45",
            "afternoonStart" to "15:30", "afternoonEnd" to "16:30",
            "eveningStart" to "19:00", "eveningEnd" to "20:00")

        private fun prefs(ctx: Context) = ctx.getSharedPreferences("config", Context.MODE_PRIVATE)

        fun load(ctx: Context) = EventAlarmSettings(
            runCatching { JSONObject(prefs(ctx).getString(PREF, "{}")!!) }.getOrDefault(JSONObject()))

        /** Applies the keys present in [change]; throws on a bad value (shown on the setup page). */
        @Synchronized
        fun update(ctx: Context, change: JSONObject) {
            val o = load(ctx).o
            for (k in change.keys()) when (k) {
                "maxMinutes" -> o.put(k, change.getInt(k).coerceIn(0, 240))
                "snoozeMinutes" -> o.put(k, change.getInt(k).coerceIn(1, 60))
                "leads" -> change.getJSONArray(k).let { a ->
                    o.put(k, JSONArray((0 until a.length()).map { a.getInt(it).coerceIn(0, 24 * 60) }.distinct()))
                }
                "chores", "routines" -> o.put(k, change.getBoolean(k))
                "offCalendars", "offMembers" -> o.put(k, change.getJSONArray(k))
                "byDay" -> o.put(k, changeDays(load(ctx).byDay, change.getJSONObject(k)))
                in DEFAULT_TIMES -> o.put(k, EventAlarmPlan.checkTime(change.getString(k)))
            }
            prefs(ctx).edit().putString(PREF, o.toString()).commit()
        }

        /** Adds the times in [change] to each weekday's own; null puts that day back to every day's times. */
        private fun changeDays(days: JSONObject, change: JSONObject): JSONObject {
            for (d in change.keys()) {
                require(d.toIntOrNull() in 1..7) { "that isn't a weekday" }
                if (change.isNull(d)) { days.remove(d); continue }
                val times = change.getJSONObject(d)
                val own = days.optJSONObject(d) ?: JSONObject()
                for (k in times.keys()) {
                    require(k in DEFAULT_TIMES) { "unknown time" }
                    own.put(k, EventAlarmPlan.checkTime(times.getString(k)))
                }
                days.put(d, own)
            }
            return days
        }
    }
}

internal fun JSONArray.strings(): Set<String> = (0 until length()).map { optString(it) }.toSet()
