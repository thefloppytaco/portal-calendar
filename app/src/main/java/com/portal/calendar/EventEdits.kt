package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Changes to events that already exist. The change goes to the calendar the event lives
 * on, and is shown here straight away: a published feed can keep serving the old version
 * for hours, so until it changes the old version is swapped for the new one.
 */
object EventEdits {
    private const val FILE = "edited_events.json"
    private val TTL_MS = TimeUnit.DAYS.toMillis(1)

    private const val NOT_CONNECTED = "this event isn't on a calendar connected for two-way sync"

    fun canChange(ctx: Context, ev: EventInstance): Boolean =
        ev.uid.isNotEmpty() && (GoogleCal.isConnected(ctx) || CalDav.isConnected(ctx))

    /** Blocking. Throws with a readable message if the event can't be changed. */
    fun save(ctx: Context, ev: EventInstance, title: String, timing: IcsText.Timing) {
        if (!canChange(ctx, ev)) throw IllegalArgumentException(NOT_CONNECTED)
        val was = version(ev)
        val new = Version(title, timing)
        if (new == was) return
        val moved = timing.takeIf { it != was.timing }
        if (moved != null && ev.recurring)
            throw IllegalArgumentException("a repeating event can only be renamed here")
        // Only what was changed is sent: the board's copy of the rest may be out of date.
        if (!Writers.editEvent(ctx, ev, title.takeIf { it != ev.title }, moved))
            throw IllegalArgumentException(NOT_CONNECTED)
        val (same, others) = App.instance.lastEvents.partition { it.uid == ev.uid && it.feed?.url == ev.feed?.url }
        App.instance.lastEvents = (others + (swap(same, listOf(was), new) ?: same)).sortedBy { it.start }
        val feed = ev.feed ?: return
        if (feed.source == "caldav") return // read live, so it never serves the old version
        Data.mutateObject(ctx, FILE) { all ->
            val now = System.currentTimeMillis()
            all.keys().asSequence().toList().forEach {
                if (all.getJSONObject(it).optLong("at") < now - TTL_MS) all.remove(it)
            }
            // Edited more than once: the feed may still be on any of the earlier versions.
            val old = all.optJSONObject(key(feed, ev.uid))?.getJSONArray("old") ?: JSONArray()
            old.put(json(was))
            all.put(key(feed, ev.uid), JSONObject().put("old", old).put("new", json(new)).put("at", now))
        }
    }

    /** What [feed] just delivered, with events edited here swapped for their new version. */
    fun apply(ctx: Context, feed: FeedConfig, events: List<EventInstance>): List<EventInstance> {
        if (feed.source == "caldav") return events
        val all = Data.readObject(ctx, FILE)
        val cut = System.currentTimeMillis() - TTL_MS
        return events.groupBy { it.uid }.flatMap { (uid, same) ->
            val edit = all.optJSONObject(key(feed, uid))?.takeIf { it.optLong("at") > cut } ?: return@flatMap same
            val old = edit.getJSONArray("old").objects().map(::version)
            swap(same, old, version(edit.getJSONObject("new"))) ?: same.also {
                Data.mutateObject(ctx, FILE) { o -> // unless it was edited again just now
                    if (o.optJSONObject(key(feed, uid))?.optLong("at") == edit.optLong("at")) o.remove(key(feed, uid))
                }
            }
        }.sortedBy { it.start }
    }

    internal data class Version(val title: String, val timing: IcsText.Timing)

    /**
     * The [events] of one UID with any [old] version swapped for the [new] one. Null once the
     * new version itself is there: from then on an old version means someone changed it back.
     */
    internal fun swap(events: List<EventInstance>, old: List<Version>, new: Version): List<EventInstance>? {
        if (events.any { if (it.recurring) it.title == new.title else version(it) == new }) return null
        return events.map { ev ->
            when {
                ev.recurring -> if (old.any { it.title == ev.title }) ev.copy(title = new.title) else ev
                version(ev) in old -> ev.copy(title = new.title, start = new.timing.start,
                    end = new.timing.end, allDay = new.timing.allDay)
                else -> ev
            }
        }
    }

    /** The events on [days] days from [first], or from today, for the phone page. */
    fun upcomingJson(ctx: Context, first: LocalDate = LocalDate.now(), days: Long = 14): String {
        val zone = ZoneId.systemDefault()
        val from = first.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = first.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli()
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        val out = JSONArray()
        App.instance.lastEvents.filter { it.end > from && it.start < to }.forEach {
            out.put(json(version(it)).put("uid", it.uid)
                // The Portal's own clock time: the phone or laptop may be set to another time zone.
                .put("local", fmt.format(Date(it.start)))
                .put("feed", it.feedName).put("recurring", it.recurring)
                .put("color", String.format("#%06X", 0xFFFFFF and it.color)).put("canChange", canChange(ctx, it)))
        }
        return out.toString()
    }

    fun find(uid: String, start: Long, feedName: String): EventInstance =
        App.instance.lastEvents.firstOrNull { it.uid == uid && it.start == start && it.feedName == feedName }
            ?: throw IllegalArgumentException("that event has changed, so reload the page and try again")

    private fun key(feed: FeedConfig, uid: String) = uid + "\n" + feed.url

    private fun version(ev: EventInstance) = Version(ev.title, IcsText.Timing(ev.start, ev.end, ev.allDay))

    private fun version(o: JSONObject) = Version(o.getString("title"),
        IcsText.Timing(o.getLong("start"), o.getLong("end"), o.getBoolean("allDay")))

    private fun json(v: Version) = JSONObject().put("title", v.title)
        .put("start", v.timing.start).put("end", v.timing.end).put("allDay", v.timing.allDay)
}
