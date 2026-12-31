package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Changes to events that already exist. The change goes to the calendar the event lives
 * on, and is shown here straight away: a published feed can keep serving the old version
 * for hours, so until it changes the old version is swapped for the new one.
 */
object EventEdits {
    private const val FILE = "edited_events.json"
    private val TTL_MS = TimeUnit.DAYS.toMillis(1)

    fun canChange(ctx: Context, ev: EventInstance): Boolean =
        ev.uid.isNotEmpty() && (GoogleCal.isConnected(ctx) || CalDav.isConnected(ctx))

    /** Blocking. Throws with a readable message if the event can't be changed. */
    fun save(ctx: Context, ev: EventInstance, title: String, timing: IcsText.Timing) {
        val moved = timing.takeIf { it != IcsText.Timing(ev.start, ev.end, ev.allDay) }
        if (moved == null && title == ev.title) return
        if (moved != null && ev.recurring)
            throw IllegalArgumentException("a repeating event can only be renamed here")
        if (!Writers.editEvent(ctx, ev.uid, title, moved))
            throw IllegalArgumentException("this event isn't on a calendar connected for two-way sync")
        Data.mutateObject(ctx, FILE) { all ->
            val now = System.currentTimeMillis()
            all.keys().asSequence().toList().forEach {
                if (all.getJSONObject(it).optLong("at") < now - TTL_MS) all.remove(it)
            }
            // Edited more than once: the feed may still be on any of the earlier versions.
            val old = all.optJSONObject(ev.uid)?.getJSONArray("old") ?: JSONArray()
            old.put(json(ev))
            val new = ev.copy(title = title, start = timing.start, end = timing.end, allDay = timing.allDay)
            all.put(ev.uid, JSONObject().put("old", old).put("new", json(new)).put("at", now))
        }
        App.instance.lastEvents = apply(ctx, App.instance.lastEvents)
    }

    fun apply(ctx: Context, events: List<EventInstance>): List<EventInstance> {
        val all = Data.readObject(ctx, FILE)
        val cut = System.currentTimeMillis() - TTL_MS
        return events.map { ev ->
            val edit = all.optJSONObject(ev.uid)?.takeIf { it.optLong("at") > cut } ?: return@map ev
            val new = edit.getJSONObject("new")
            val old = edit.getJSONArray("old").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            when {
                ev.recurring ->
                    if (old.any { it.getString("title") == ev.title }) ev.copy(title = new.getString("title")) else ev
                old.any { it.toString() == json(ev).toString() } -> ev.copy(
                    title = new.getString("title"), start = new.getLong("start"),
                    end = new.getLong("end"), allDay = new.getBoolean("allDay"))
                else -> ev
            }
        }.sortedBy { it.start }
    }

    /** Today and the next [days] days, for the phone page. */
    fun upcomingJson(ctx: Context, days: Int = 14): String {
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val from = today.timeInMillis
        val to = today.apply { add(Calendar.DAY_OF_MONTH, days) }.timeInMillis
        val out = JSONArray()
        App.instance.lastEvents.filter { it.end > from && it.start < to }.forEach {
            out.put(json(it).put("uid", it.uid).put("feed", it.feedName).put("recurring", it.recurring)
                .put("color", String.format("#%06X", 0xFFFFFF and it.color)).put("canChange", canChange(ctx, it)))
        }
        return out.toString()
    }

    fun find(uid: String, start: Long): EventInstance =
        App.instance.lastEvents.firstOrNull { it.uid == uid && it.start == start }
            ?: throw IllegalArgumentException("that event has changed, so reload the page and try again")

    private fun json(ev: EventInstance) = JSONObject().put("title", ev.title)
        .put("start", ev.start).put("end", ev.end).put("allDay", ev.allDay)
}
