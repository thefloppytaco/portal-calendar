package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Someone's birthday; [year] is null if their age shouldn't be shown. */
data class Birthday(val name: String, val day: MonthDay, val year: Int?, val id: String = "") {
    /** The first one on or after [from]. 29 February falls on the 28th in other years. */
    fun next(from: LocalDate): LocalDate =
        day.atYear(from.year).let { if (it < from) day.atYear(from.year + 1) else it }

    fun title(on: LocalDate): String {
        val age = year?.let { on.year - it } ?: 0
        return if (age > 0) "$name turns $age" else "$name's birthday"
    }

    /** "Ann turns 9 tomorrow". */
    fun countdown(today: LocalDate): String = next(today).let { title(it) + Birthdays.whenIs(it, today) }
}

/** Birthdays shown on the calendar as all-day events, with a countdown in the sidebar. */
object Birthdays {
    const val FILE = "birthdays.json"
    private const val SOON_DAYS = 30L
    private val COLOR = 0xFFC2477F.toInt()

    private fun all(ctx: Context): List<Birthday> = Data.readArray(ctx, FILE).let { a ->
        // Imported and synced files aren't checked, and a bad entry here would crash the board at start.
        (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                Birthday(o.getString("name"), MonthDay.of(o.getInt("month"), o.getInt("day")),
                    o.optInt("year").takeIf { it > 0 }, o.optString("id"))
            }.getOrNull()
        }
    }

    /** All-day events over the same span as the feeds, for the calendar views. */
    fun events(ctx: Context): List<EventInstance> {
        val now = System.currentTimeMillis()
        val from = now - SyncManager.WINDOW_PAST_DAYS * SyncManager.DAY_MS
        val to = now + SyncManager.WINDOW_FUTURE_DAYS * SyncManager.DAY_MS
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

    fun soon(ctx: Context): String? = soon(all(ctx), LocalDate.now())?.let { "🎂 $it" }

    /** The next birthday within a month, leaving out today's (already on today's list). */
    fun soon(all: List<Birthday>, today: LocalDate): String? {
        val (on, who) = all.groupBy { it.next(today) }.filterKeys { it > today && it <= today.plusDays(SOON_DAYS) }
            .minByOrNull { it.key } ?: return null
        return when (who.size) {
            1 -> who[0].countdown(today)
            2 -> "${who[0].name} and ${who[1].name}: birthdays" + whenIs(on, today)
            else -> "${who[0].name} and ${who.size - 1} others: birthdays" + whenIs(on, today)
        }
    }

    fun whenIs(on: LocalDate, today: LocalDate): String =
        when (val days = ChronoUnit.DAYS.between(today, on)) { 0L -> " today"; 1L -> " tomorrow"; else -> " in $days days" }

    /** Sorted by who is next, with the countdown worded for the setup page. */
    fun json(ctx: Context): String {
        val today = LocalDate.now()
        val out = JSONArray()
        all(ctx).sortedBy { it.next(today) }.forEach {
            out.put(JSONObject().put("id", it.id).put("name", it.name).put("countdown", it.countdown(today))
                .put("title", it.title(it.next(today))).put("date", it.next(today).toString()))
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
                // Typing "18" for the year gives 0018.
                if (date.year < 1900) throw IllegalArgumentException("enter the year with four digits")
                Data.mutate(ctx, FILE) { it.put(JSONObject().put("id", UUID.randomUUID().toString())
                    .put("name", name).put("month", date.monthValue).put("day", date.dayOfMonth)
                    .put("year", if (action.optBoolean("showAge", true)) date.year else 0)) }
            }
            "delete" -> Data.mutate(ctx, FILE) { arr ->
                for (i in arr.length() - 1 downTo 0)
                    if (arr.optJSONObject(i)?.optString("id") == action.getString("id")) arr.remove(i)
            }
            else -> throw IllegalArgumentException("unknown action")
        }
        FamilySync.pushIfSpoke(ctx, "birthdays", action.toString())
        App.instance.notifyDataChanged()
        return json(ctx)
    }
}
