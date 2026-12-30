package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * What the alarm rings for and for how long. Every calendar rings unless switched off;
 * chores and routines are opt-in. Members apply to chores and routines only, because a
 * calendar isn't tied to a member. Stored as one JSON pref, per Portal.
 */
class EventAlarmSettings private constructor(private val o: JSONObject) {
    /** Minutes before the alarm stops by itself; 0 = never. */
    val maxMinutes get() = o.optInt("maxMinutes", 0)
    private val chores get() = o.optBoolean("chores")
    private val routines get() = o.optBoolean("routines")
    private val offCalendars get() = strings("offCalendars")
    private val offMembers get() = strings("offMembers")

    private fun strings(key: String): Set<String> =
        o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() }.orEmpty()

    /** [key] is a section plus "Start" or "End"; empty means no ring. */
    private fun time(key: String) = o.optString(key, DEFAULT_TIMES.getValue(key))

    /** Everything that could ring, from the synced [events] and the family's chores and routines. */
    fun items(ctx: Context, events: List<EventInstance>, now: Long): List<EventAlarmPlan.Item> {
        val store = ConfigStore(ctx)
        val names = Members.all(ctx).associate { it.id to it.name }
        val out = ArrayList(EventAlarmPlan.events(events, offCalendars))
        if (chores && store.featureEnabled("chores"))
            for (c in due(JSONObject(Chores.statusJson(ctx)), "chores"))
                for ((edge, label) in EDGES) {
                    val minutes = EventAlarmPlan.minutes(c.optString("alarm$edge")) ?: continue
                    val who = names[c.optString("memberId")]
                    val title = "$label: ${c.optString("title")}" + if (who != null) " · $who" else ""
                    for (day in EventAlarmPlan.daily(minutes, now))
                        if (c.isDue(day, now, Chores::isDueOn)) out.add(EventAlarmPlan.Item(day.timeInMillis,
                            EventAlarmPlan.Due(EventAlarmPlan.Kind.CHORE, title)))
                }
        if (routines && store.featureEnabled("routines", default = false)) {
            val items = due(JSONObject(Routines.statusJson(ctx)), "items")
            for (section in SECTIONS) for ((edge, label) in EDGES) {
                val minutes = EventAlarmPlan.minutes(time(section + edge)) ?: continue
                for (day in EventAlarmPlan.daily(minutes, now)) {
                    val left = items.filter { it.optString("section") == section &&
                        it.isDue(day, now, Routines::isDueOn) }
                    if (left.isEmpty()) continue
                    val who = left.mapNotNull { names[it.optString("memberId")] }.distinct()
                    val title = "$label: $section routine" +
                        if (who.isEmpty()) "" else " · " + who.joinToString(", ")
                    out.add(EventAlarmPlan.Item(day.timeInMillis,
                        EventAlarmPlan.Due(EventAlarmPlan.Kind.ROUTINE, title)))
                }
            }
        }
        return out
    }

    /** The [key] entries whose member's alarms are on, each marked if already done today. */
    private fun due(status: JSONObject, key: String): List<JSONObject> {
        val arr = status.getJSONArray(key)
        val done = status.getJSONArray("doneToday").let { d -> (0 until d.length()).map { d.optString(it) }.toSet() }
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optString("memberId") !in offMembers }
            .onEach { it.put("doneToday", it.optString("id") in done) }
    }

    private fun JSONObject.isDue(day: Calendar, now: Long, dueOn: (JSONObject, String, Int) -> Boolean): Boolean {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = fmt.format(day.time)
        if (optBoolean("doneToday") && date == fmt.format(now)) return false
        return dueOn(this, date, day.get(Calendar.DAY_OF_WEEK))
    }

    /** For the setup page: the choices, with every calendar and member listed. */
    fun json(ctx: Context): JSONObject {
        val store = ConfigStore(ctx)
        val out = JSONObject().put("maxMinutes", maxMinutes).put("chores", chores).put("routines", routines)
            .put("choresTab", store.featureEnabled("chores"))
            .put("routinesTab", store.featureEnabled("routines", default = false))
        for (k in DEFAULT_TIMES.keys) out.put(k, time(k))
        return out
            .put("calendars", JSONArray(store.feeds().filter { it.kind != "inbox" }.map { it.name }.distinct()
                .map { JSONObject().put("id", it).put("name", it).put("on", it !in offCalendars) }))
            .put("members", JSONArray(Members.all(ctx)
                .map { JSONObject().put("id", it.id).put("name", it.name).put("on", it.id !in offMembers) }))
    }

    companion object {
        private const val PREF = "event_alarm_settings"
        /** Chores and routines can ring when it's time to start, when they should be done, or both. */
        private val EDGES = listOf("Start" to "Start", "End" to "Finish")
        private val SECTIONS = listOf("morning", "afternoon", "evening")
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
            if (change.has("maxMinutes")) o.put("maxMinutes", change.getInt("maxMinutes").coerceIn(0, 240))
            for (k in listOf("chores", "routines")) if (change.has(k)) o.put(k, change.getBoolean(k))
            for (k in listOf("offCalendars", "offMembers")) if (change.has(k)) o.put(k, change.getJSONArray(k))
            for (k in DEFAULT_TIMES.keys) if (change.has(k)) {
                val t = change.getString(k)
                if (t.isNotEmpty() && EventAlarmPlan.minutes(t) == null)
                    throw IllegalArgumentException("that isn't a valid time")
                o.put(k, t)
            }
            prefs(ctx).edit().putString(PREF, o.toString()).commit()
        }
    }
}
