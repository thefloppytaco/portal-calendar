package com.portal.calendar

import biweekly.Biweekly
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes and edits iCalendar text. Pure string work, so it is unit-tested without Android. */
object IcsText {
    /** How often a new event repeats: what the API calls it, what people read, and the rule. */
    enum class Repeat(val key: String, val label: String, val rule: String?) {
        NEVER("", "Doesn't repeat", null),
        DAILY("daily", "Every day", "FREQ=DAILY"),
        WEEKLY("weekly", "Every week", "FREQ=WEEKLY"),
        FORTNIGHTLY("fortnightly", "Every 2 weeks", "FREQ=WEEKLY;INTERVAL=2"),
        MONTHLY("monthly", "Every month", "FREQ=MONTHLY"),
        YEARLY("yearly", "Every year", "FREQ=YEARLY");

        companion object {
            fun of(key: String): Repeat = entries.firstOrNull { it.key == key }
                ?: throw IllegalArgumentException("unknown repeat")
        }
    }

    /** When an event happens. All-day ends are exclusive, as everywhere else in the app. */
    data class Timing(val start: Long, val end: Long, val allDay: Boolean)

    private val DATE = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)
    private val LOCAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.US)

    private fun utc(millis: Long) = LOCAL.format(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC)) + "Z"

    fun newEvent(uid: String, title: String, timing: Timing, repeat: Repeat, zone: ZoneId, now: Long): String {
        // A series needs a real time zone, or it would move by an hour when the clocks change.
        val zoned = repeat.rule != null && !timing.allDay
        val lines = ArrayList<String>()
        lines += listOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Portal Family Calendar//EN")
        if (zoned) lines += timeZone(zone, timing.start)
        lines += listOf("BEGIN:VEVENT", "UID:$uid", "DTSTAMP:" + utc(now), "SUMMARY:" + escape(title))
        lines += if (zoned) listOf("DTSTART" to timing.start, "DTEND" to timing.end).map { (name, at) ->
            "$name;TZID=${zone.id}:" + LOCAL.format(Instant.ofEpochMilli(at).atZone(zone))
        } else times(timing, zone)
        repeat.rule?.let { lines += "RRULE:$it" }
        lines += listOf("END:VEVENT", "END:VCALENDAR")
        return lines.joinToString("") { fold(it) }
    }

    /**
     * [ics] with its event renamed if [title] is given and moved if [timing] is. Every other
     * line (places, invitations, reminders…) is kept exactly as it was. In a series, single
     * dates that were given a name of their own keep it: see [renames].
     */
    fun edit(ics: String, title: String?, oldTitle: String, timing: Timing?, zone: ZoneId, now: Long): String {
        // In file order, the same order as the BEGIN:VEVENT lines below.
        val events = Biweekly.parse(ics).all().flatMap { it.events }
        val main = events.firstOrNull { it.recurrenceId == null }?.summary?.value
        val rename = events.map { title != null && renames(it.recurrenceId == null, it.summary?.value, main, oldTitle) }
        if (timing == null && true !in rename || events.isEmpty()) throw IllegalArgumentException(CHANGED)
        var index = -1
        val stack = ArrayList<String>()
        val out = StringBuilder()
        val event = StringBuilder()
        var sequence = 0
        for (raw in ics.split(Regex("\r?\n(?![ \t])")).filter { it.isNotBlank() }) {
            val line = raw.replace(Regex("\r?\n[ \t]"), "")
            val name = line.takeWhile { it != ':' && it != ';' }.uppercase(Locale.US)
            val value = line.substringAfter(':').trim()
            val inEvent = stack.lastOrNull() == "VEVENT"
            val into = if ("VEVENT" in stack) event else out
            if (name == "BEGIN" && value.equals("VEVENT", true)) index++
            val renamed = rename.getOrElse(index) { false }
            when {
                inEvent && !renamed && timing == null && name != "BEGIN" && name != "END" -> into.append(raw).append("\r\n")
                name == "BEGIN" -> { stack.add(value.uppercase(Locale.US)); into.append(raw).append("\r\n") }
                name == "END" && inEvent -> {
                    stack.removeAt(stack.size - 1)
                    val fresh = ArrayList<String>()
                    if (renamed || timing != null)
                        fresh += listOf("DTSTAMP:" + utc(now), "LAST-MODIFIED:" + utc(now), "SEQUENCE:${sequence + 1}")
                    if (renamed) fresh += "SUMMARY:" + escape(title!!)
                    if (timing != null) fresh += times(timing, zone)
                    out.append(fresh.joinToString("") { fold(it) }).append(event).append(raw).append("\r\n")
                    event.setLength(0)
                    sequence = 0
                }
                name == "END" -> { stack.dropLastEntry(); into.append(raw).append("\r\n") }
                inEvent && name == "SEQUENCE" -> sequence = value.toIntOrNull() ?: 0
                inEvent && (name in listOf("DTSTAMP", "LAST-MODIFIED") || renamed && name == "SUMMARY") -> {}
                inEvent && timing != null && name in listOf("DTSTART", "DTEND", "DURATION") -> {}
                inEvent && timing != null && name in listOf("RRULE", "RDATE", "RECURRENCE-ID") ->
                    throw IllegalArgumentException("a repeating event can only be renamed here")
                else -> into.append(raw).append("\r\n")
            }
        }
        return out.toString()
    }

    const val CHANGED = "that event has changed, so refresh and try again"

    /**
     * Whether renaming a series also renames this part of it. The main event always is. A single
     * changed date is only if it has the series' name, now ([mainTitle]) or as the board last saw it.
     */
    fun renames(isMain: Boolean, title: String?, mainTitle: String?, oldTitle: String): Boolean =
        isMain || title.orEmpty().trim().let { it == mainTitle?.trim() || it == oldTitle }

    // List.removeLast() resolves to a JDK 21 method that older Androids don't have.
    private fun ArrayList<String>.dropLastEntry() { if (isNotEmpty()) removeAt(size - 1) }

    private fun times(t: Timing, zone: ZoneId): List<String> =
        listOf("DTSTART" to t.start, "DTEND" to t.end).map { (name, at) ->
            if (t.allDay) "$name;VALUE=DATE:" + DATE.format(Instant.ofEpochMilli(at).atZone(zone)) else "$name:" + utc(at)
        }

    /** The zone's clock changes from the one in force at [from] for ten years. Apps that know the name use their own. */
    private fun timeZone(zone: ZoneId, from: Long): List<String> {
        val rules = zone.rules
        val start = Instant.ofEpochMilli(from)
        val changes = generateSequence(rules.previousTransition(start) ?: rules.nextTransition(start)) {
            rules.nextTransition(it.instant)
        }.takeWhile { it.instant < start.plusSeconds(10L * 366 * 24 * 3600) }.toList()
        fun offset(o: ZoneOffset) = String.format(Locale.US, "%s%02d%02d",
            if (o.totalSeconds < 0) "-" else "+", Math.abs(o.totalSeconds) / 3600, Math.abs(o.totalSeconds) / 60 % 60)
        fun block(kind: String, at: String, before: ZoneOffset, after: ZoneOffset) = listOf("BEGIN:$kind",
            "DTSTART:$at", "TZOFFSETFROM:" + offset(before), "TZOFFSETTO:" + offset(after), "END:$kind")
        val blocks = if (changes.isEmpty()) rules.getOffset(start).let { block("STANDARD", "19700101T000000", it, it) }
            else changes.flatMap {
                block(if (rules.isDaylightSavings(it.instant)) "DAYLIGHT" else "STANDARD",
                    LOCAL.format(it.dateTimeBefore), it.offsetBefore, it.offsetAfter)
            }
        return listOf("BEGIN:VTIMEZONE", "TZID:${zone.id}") + blocks + "END:VTIMEZONE"
    }

    private fun escape(s: String): String = s
        .replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    /** One content line, wrapped at 75 bytes without splitting a character. */
    private fun fold(line: String): String {
        val sb = StringBuilder()
        var used = 0
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val ch = String(Character.toChars(cp))
            val size = ch.toByteArray(Charsets.UTF_8).size
            if (used + size > 75) { sb.append("\r\n "); used = 1 }
            sb.append(ch); used += size; i += ch.length
        }
        return sb.append("\r\n").toString()
    }
}
