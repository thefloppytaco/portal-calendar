package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Keeps each child's points and gems. They outlive the day-by-day history they are worked out from. */
object Stickers {
    const val FILE = "stickers.json"
    /** Longer than [TaskHistory] remembers, so a day is never counted both on its own and in the total. */
    private const val KEEP_DAYS = 40L

    private fun row(o: JSONObject) = StickerBook.Row(o.optString("memberId"), o.optString("date"), o.optInt("points"),
        o.optJSONArray("gems").let { g -> StickerBook.GEMS.indices.map { g?.optInt(it) ?: 0 } })

    private fun rows(ctx: Context): Pair<List<StickerBook.Row>, List<StickerBook.Row>> {
        val saved = Data.readArray(ctx, FILE).objects().map(::row)
        val today = LocalDate.now()
        // A Portal that copies another's data only adds what was just ticked; the other one keeps the score.
        val days = TaskHistory.note(ctx).objects()
            .filter { !FamilySync.isSpoke(ctx) || it.optString("date") == "$today" }
            .associate { d -> d.getString("date").let { it to
                StickerBook.day(it, d.getJSONArray("tasks").objects().map(TaskHistory.Task::of)) } }
        return saved to StickerBook.merge(saved, days, "${today.minusDays(KEEP_DAYS)}")
    }

    fun scores(ctx: Context): Map<String, StickerBook.Score> = synchronized(Data) { StickerBook.scores(rows(ctx).second) }

    /** Saves what has been earned so far. */
    fun note(ctx: Context) = synchronized(Data) {
        val (saved, now) = rows(ctx)
        if (now != saved && !FamilySync.isSpoke(ctx)) Data.writeArray(ctx, FILE, JSONArray(now.map {
            JSONObject().put("memberId", it.memberId).put("date", it.date).put("points", it.points).put("gems", JSONArray(it.gems))
        }))
    }
}
