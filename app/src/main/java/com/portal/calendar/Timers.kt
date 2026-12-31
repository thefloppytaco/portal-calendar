package com.portal.calendar

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One countdown. While paused, [left] is what remains and [end] is 0. */
data class KitchenTimer(val id: String, val label: String, val end: Long, val left: Long = 0) {
    val paused get() = end == 0L
    fun remaining(now: Long): Long = if (paused) left else maxOf(0, end - now)
    fun toggled(now: Long) = if (paused) copy(end = now + left, left = 0) else copy(end = 0, left = remaining(now))
    fun longer(ms: Long) = if (paused) copy(left = left + ms) else copy(end = end + ms)

    companion object {
        /** "4:05" or "1:02:03", rounded up so it reads 0:00 only when it rings. */
        fun clock(ms: Long): String {
            val s = (ms + 999) / 1000
            return if (s < 3600) "%d:%02d".format(s / 60, s % 60)
                else "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        }
    }
}

/**
 * Countdown timers for this Portal. They ring with the event alarm's sound and Stop
 * screen, whether or not event alarms are turned on, and survive the app closing.
 */
object Timers {
    const val PREF = "timers"
    const val EXTRA_TIMERS = "timers"
    private const val MAX = 6
    private const val STALE_MS = 10 * 60_000L // e.g. the Portal was off: too late to be useful

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<KitchenTimer> {
        val a = JSONArray(prefs(ctx).getString(PREF, "[]"))
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            KitchenTimer(it.getString("id"), it.getString("label"), it.getLong("end"), it.getLong("left"))
        }
    }

    @Synchronized
    private fun change(ctx: Context, edit: (List<KitchenTimer>) -> List<KitchenTimer>) {
        val a = JSONArray()
        edit(all(ctx)).forEach {
            a.put(JSONObject().put("id", it.id).put("label", it.label).put("end", it.end).put("left", it.left))
        }
        prefs(ctx).edit().putString(PREF, a.toString()).commit()
        arm(ctx)
        App.instance.notifyDataChanged()
    }

    fun start(ctx: Context, label: String, ms: Long) = change(ctx) {
        if (it.size >= MAX) throw IllegalArgumentException("that's enough timers, so stop one first")
        it + KitchenTimer(UUID.randomUUID().toString(), label.trim().take(40).ifEmpty { "Timer" },
            System.currentTimeMillis() + ms)
    }

    fun mutate(ctx: Context, o: JSONObject): String {
        fun edit(f: (KitchenTimer) -> KitchenTimer?) = o.getString("id").let { id ->
            change(ctx) { all -> all.mapNotNull { if (it.id == id) f(it) else it } }
        }
        when (o.getString("action")) {
            "start" -> start(ctx, o.optString("label"), o.getInt("minutes").coerceIn(1, 24 * 60) * 60_000L)
            "pause" -> edit { it.toggled(System.currentTimeMillis()) }
            "add" -> edit { it.longer(o.getInt("minutes").coerceIn(1, 60) * 60_000L) }
            "stop" -> edit { null }
            else -> throw IllegalArgumentException("unknown action")
        }
        return statusJson(ctx)
    }

    fun statusJson(ctx: Context): String {
        val now = System.currentTimeMillis()
        val a = JSONArray()
        all(ctx).forEach {
            a.put(JSONObject().put("id", it.id).put("label", it.label)
                .put("remaining", it.remaining(now)).put("paused", it.paused))
        }
        return JSONObject().put("timers", a).toString()
    }

    /** Sets the system alarm for whichever finishes first. Also called on every process start. */
    fun arm(ctx: Context) {
        val next = all(ctx).filter { !it.paused }.minByOrNull { it.end }
        val am = ctx.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getForegroundService(ctx, 3, Intent(ctx, EventAlarmService::class.java)
            .putExtra(EXTRA_TIMERS, true)
            .putExtra(EventAlarm.EXTRA_DUE, listOfNotNull(next).map { due(it).encoded }.toTypedArray()), PendingIntent.FLAG_UPDATE_CURRENT)
        if (next == null) am.cancel(ring)
        else am.setAlarmClock(AlarmManager.AlarmClockInfo(next.end, null), ring) // never delayed or spaced out
    }

    private fun due(t: KitchenTimer) = EventAlarmPlan.Due(EventAlarmPlan.Kind.TIMER, t.label, t.end)

    /** Clears finished timers and returns those that finished recently enough to ring for. */
    fun claim(ctx: Context): List<EventAlarmPlan.Due> {
        val now = System.currentTimeMillis()
        val done = all(ctx).filter { !it.paused && it.end <= now }
        if (done.isNotEmpty()) change(ctx) { it - done.toSet() }
        return done.filter { it.end > now - STALE_MS }.map(::due)
    }
}
