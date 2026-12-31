package com.portal.calendar

import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Someone's birthday; [year] is null if their age shouldn't be shown. */
data class Birthday(val name: String, val day: MonthDay, val year: Int?) {
    /** The first one on or after [from]. 29 February falls on the 28th in other years. */
    fun next(from: LocalDate): LocalDate =
        day.atYear(from.year).let { if (it < from) day.atYear(from.year + 1) else it }

    fun title(on: LocalDate): String {
        val age = year?.let { on.year - it } ?: 0
        return if (age > 0) "$name turns $age" else "$name's birthday"
    }

    /** "Ann turns 9 tomorrow". */
    fun countdown(today: LocalDate): String {
        val on = next(today)
        val days = ChronoUnit.DAYS.between(today, on)
        return title(on) + when (days) { 0L -> " today"; 1L -> " tomorrow"; else -> " in $days days" }
    }
}

/** Birthdays shown on the calendar as all-day events, with a countdown in the sidebar. */
object Birthdays {
    const val FILE = "birthdays.json"
    private const val SOON_DAYS = 30L
    private val COLOR = Color.parseColor("#C2477F")

    private fun all(ctx: Context): List<Birthday> = Data.readArray(ctx, FILE).let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Birthday(it.getString("name"), MonthDay.of(it.getInt("month"), it.getInt("day")),
                it.optInt("year").takeIf { y -> y > 0 })
        }
    }

    /** All-day events between two moments, for the calendar views. */
    fun events(ctx: Context, from: Long, to: Long): List<EventInstance> {
        val zone = ZoneId.systemDefault()
        fun date(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        fun millis(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        return all(ctx).flatMap { b ->
            generateSequence(b.next(date(from))) { b.next(it.plusDays(1)) }.takeWhile { it <= date(to) }.map {
                EventInstance(millis(it), millis(it.plusDays(1)), true, "🎂 " + b.title(it), null, "Birthdays", COLOR,
                    recurring = true)
            }
        }
    }

    /** The next birthday within a month, once it isn't already on today's list. */
    fun soon(ctx: Context): String? {
        val today = LocalDate.now()
        return all(ctx).filter { it.next(today) > today }.minByOrNull { it.next(today) }
            ?.takeIf { ChronoUnit.DAYS.between(today, it.next(today)) <= SOON_DAYS }
            ?.let { "🎂 " + it.countdown(today) }
    }

    /** Sorted by who is next, with the countdown worded for the setup page. */
    fun json(ctx: Context): String {
        val today = LocalDate.now()
        val raw = Data.readArray(ctx, FILE)
        val out = JSONArray()
        all(ctx).mapIndexed { i, b -> b to raw.getJSONObject(i) }.sortedBy { it.first.next(today) }.forEach { (b, o) ->
            out.put(JSONObject(o.toString()).put("countdown", b.countdown(today)))
        }
        return out.toString()
    }

    fun mutate(ctx: Context, action: JSONObject): String {
        when (action.getString("action")) {
            "add" -> {
                val name = action.getString("name").trim()
                if (name.isEmpty()) throw IllegalArgumentException("whose birthday is it?")
                val date = runCatching { LocalDate.parse(action.getString("date")) }.getOrNull()
                    ?: throw IllegalArgumentException("pick a date")
                if (date > LocalDate.now()) throw IllegalArgumentException("that date hasn't happened yet")
                Data.mutate(ctx, FILE) { it.put(JSONObject().put("id", UUID.randomUUID().toString())
                    .put("name", name).put("month", date.monthValue).put("day", date.dayOfMonth)
                    .put("year", if (action.optBoolean("showAge", true)) date.year else 0)) }
            }
            "delete" -> Data.mutate(ctx, FILE) { arr ->
                for (i in arr.length() - 1 downTo 0)
                    if (arr.getJSONObject(i).optString("id") == action.getString("id")) arr.remove(i)
            }
            else -> throw IllegalArgumentException("unknown action")
        }
        FamilySync.pushIfSpoke(ctx, "birthdays", action.toString())
        App.instance.notifyDataChanged()
        return json(ctx)
    }
}
