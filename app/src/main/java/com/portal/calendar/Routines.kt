package com.portal.calendar

import android.content.Context
import android.text.format.DateFormat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Kids' get-ready checklists ("routines") — the same shape as [Chores] but
 * without the star economy: a routine item is a thing to tick off as part of a
 * daily routine (pack homework, brush teeth, lunchbox in the bag), grouped by a
 * time-of-day [section] (morning / afternoon / evening / anytime, or "fixed" with
 * its own start and end as "HH:mm") so a column
 * reads like a real morning list. An item belongs to a member ("" = anyone) and
 * repeats on chosen weekdays (1=Sun … 7=Sat) or is a one-time reminder.
 *
 * Completions are an append-only {itemId, date} log; toggling today adds/removes
 * the entry, and everything resets each morning. There are no points and no
 * goals — finishing the list IS the reward — so this stays deliberately simpler
 * than Chores.
 *
 * Off by default (see [ConfigStore.featureEnabled]); the tab only appears once a
 * family switches Routines on, keeping the board uncluttered for those who don't
 * want it.
 */
object Routines {
    private const val FILE = "routines.json"
    private const val DONE = "routine_done.json"

    /** Display order + default icon for the time-of-day sections. */
    val SECTIONS = listOf(
        "morning" to "☀️", "afternoon" to "🌤️", "evening" to "🌙", FIXED to "🕒", "anytime" to "🔁")

    /** The section for items with their own start and end time. */
    const val FIXED = "fixed"

    fun sectionName(section: String) =
        if (section == FIXED) "Fixed time" else section.replaceFirstChar { it.uppercase() }

    /** "16:00 – 17:00" the way this Portal writes times; empty unless the item has a fixed time. */
    fun timeRange(ctx: Context, item: JSONObject): String =
        if (item.optString("section") != FIXED) ""
        else clock(ctx, item.optString("start")) + " – " + clock(ctx, item.optString("end"))

    fun clock(ctx: Context, hhmm: String): String {
        val m = EventAlarmPlan.minutes(hhmm) ?: return ""
        return DateFormat.getTimeFormat(ctx).format(Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60)
        }.time)
    }

    /** Throws unless both are times and [end] is later the same day. */
    fun checkRange(start: String, end: String) {
        val from = EventAlarmPlan.minutes(start)
        val to = EventAlarmPlan.minutes(end)
        require(from != null && to != null) { "pick a start and an end time" }
        require(to > from) { "the end time must be after the start time" }
    }

    private fun dayFmt() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    /** [includePins] only for the board's own PIN pad — never over HTTP. */
    fun statusJson(ctx: Context, includePins: Boolean = false): String {
        var items = Data.readArray(ctx, FILE)
        // One-time items quietly retire a few days after their date (same as chores).
        val cutoff = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -3) }
        val cut = dayFmt().format(cutoff.time)
        val needsPrune = (0 until items.length()).any {
            val c = items.getJSONObject(it)
            c.optBoolean("oneTime") && c.optString("date") < cut
        }
        if (needsPrune) items = Data.mutate(ctx, FILE) { arr ->
            for (i in arr.length() - 1 downTo 0) {
                val c = arr.getJSONObject(i)
                if (c.optBoolean("oneTime") && c.optString("date") < cut) arr.remove(i)
            }
            arr
        }

        val done = Data.readArray(ctx, DONE)
        val today = dayFmt().format(Date())
        val doneToday = JSONArray()
        for (i in 0 until done.length()) {
            val d = done.getJSONObject(i)
            if (d.optString("date") == today) doneToday.put(d.optString("itemId"))
        }

        return JSONObject()
            .put("items", items)
            .put("doneToday", doneToday)
            .put("sections", JSONArray(SECTIONS.map { it.first }))
            .put("members", JSONArray(
                if (includePins) Members.json(ctx) else Members.publicJson(ctx)))
            .toString()
    }

    fun mutate(ctx: Context, action: JSONObject): String {
        when (action.getString("action")) {
            "addItem" -> {
                // One item per assignee — "memberIds" assigns several kids at once.
                val ids = action.optJSONArray("memberIds")
                val targets = if (ids != null && ids.length() > 0)
                    (0 until ids.length()).map { ids.optString(it) }
                else listOf(action.optString("memberId"))
                val items = targets.map { item(action, UUID.randomUUID().toString(), it) }
                Data.mutate(ctx, FILE) { arr -> items.forEach { arr.put(it) } }
            }
            "editItem" -> {
                val ids = action.optJSONArray("memberIds")
                val people = if (ids != null && ids.length() > 0)
                    (0 until ids.length()).map { ids.optString(it) }.distinct()
                else listOf(action.optString("memberId"))
                Data.mutate(ctx, FILE) { arr ->
                    edit(arr, action.getString("itemId"), people) { id, who -> item(action, id, who) }
                }
            }
            "deleteItem" -> {
                val id = action.getString("itemId")
                Data.mutate(ctx, FILE) { arr ->
                    for (i in arr.length() - 1 downTo 0)
                        if (arr.getJSONObject(i).optString("id") == id) arr.remove(i)
                }
                Data.mutate(ctx, DONE) { done ->
                    for (i in done.length() - 1 downTo 0)
                        if (done.getJSONObject(i).optString("itemId") == id) done.remove(i)
                }
            }
            "toggle" -> {
                val id = action.getString("itemId")
                val today = dayFmt().format(Date())
                Data.mutate(ctx, DONE) { done ->
                    var removed = false
                    for (i in done.length() - 1 downTo 0) {
                        val d = done.getJSONObject(i)
                        if (d.optString("itemId") == id && d.optString("date") == today) {
                            done.remove(i); removed = true
                        }
                    }
                    if (!removed) done.put(JSONObject().put("itemId", id).put("date", today)
                        .put("at", System.currentTimeMillis()))
                    prune(done)
                }
            }
            else -> throw IllegalArgumentException("unknown action")
        }
        FamilySync.pushIfSpoke(ctx, "routines", action.toString())
        App.instance.notifyDataChanged()
        return statusJson(ctx)
    }

    /** Changes item [id] for everyone in [people]. Changed items keep their place and id, so today's ticks stay. */
    private fun edit(arr: JSONArray, id: String, people: List<String>, make: (String, String) -> JSONObject) {
        val all = (0 until arr.length()).map { arr.getJSONObject(it) }
        val old = all.firstOrNull { it.optString("id") == id } ?: throw IllegalArgumentException("that item was removed")
        fun key(c: JSONObject) = listOf(c.optString("title").lowercase(), c.optString("section", "morning"), c.optString("start"))
        val theirs = all.filter { it !== old && key(it) == key(old) }.associate { it.optString("memberId") to it.getString("id") }
        for ((who, itemId) in share(id, old.optString("memberId"), people, theirs)) {
            val at = all.indexOfFirst { it.optString("id") == itemId }
            if (at >= 0) arr.put(at, make(itemId!!, who)) else arr.put(make(UUID.randomUUID().toString(), who))
        }
    }

    /**
     * The item each of [people] has changed when [owner]'s item [id] is, or null for a new one.
     * [theirs] is who already has the same item, so nobody ends up with it twice.
     */
    internal fun share(id: String, owner: String, people: List<String>, theirs: Map<String, String>): Map<String, String?> {
        val keeps = if (owner in people) owner else people.first()
        return people.associateWith { if (it == keeps) id else theirs[it] }
    }

    /** The item [action] describes; throws if it has no name or a wrong time. */
    private fun item(action: JSONObject, id: String, memberId: String): JSONObject {
        val title = action.getString("title").trim()
        if (title.isEmpty()) throw IllegalArgumentException("the item needs a name")
        val section = action.optString("section")
            .takeIf { s -> SECTIONS.any { it.first == s } } ?: "morning"
        val item = JSONObject().put("id", id).put("title", title).put("memberId", memberId)
            .put("section", section).put("icon", action.optString("icon").ifEmpty { "✅" })
        if (section == FIXED) {
            val start = action.optString("start")
            val end = action.optString("end")
            checkRange(start, end)
            item.put("start", start).put("end", end)
        }
        return if (action.optBoolean("oneTime", false))
            item.put("oneTime", true).put("date", action.optString("date").ifEmpty { dayFmt().format(Date()) }.also { Data.checkDate(it) })
        else item.put("days", action.optJSONArray("days") ?: JSONArray(listOf(1, 2, 3, 4, 5, 6, 7)))
    }

    /** Due on a given yyyy-MM-dd date (+ its Calendar.DAY_OF_WEEK). */
    fun isDueOn(item: JSONObject, date: String, dayOfWeek: Int): Boolean {
        if (item.optBoolean("oneTime")) return item.optString("date") == date
        val days = item.optJSONArray("days") ?: return true
        for (i in 0 until days.length()) if (days.optInt(i) == dayOfWeek) return true
        return false
    }

    /** What was ticked off on [date], and when: 0 if that was before times were kept. */
    fun ticks(ctx: Context, date: String): Map<String, Long> = Data.readArray(ctx, DONE).objects()
        .filter { it.optString("date") == date }.associate { it.optString("itemId") to it.optLong("at") }

    private fun prune(done: JSONArray) {
        val cutoff = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -14) }
        val cut = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cutoff.time)
        for (i in done.length() - 1 downTo 0)
            if (done.getJSONObject(i).optString("date") < cut) done.remove(i)
    }
}
