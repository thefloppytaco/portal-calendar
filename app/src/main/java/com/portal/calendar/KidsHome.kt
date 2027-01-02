package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/**
 * The optional home screen for kids: today at a glance along the top, a big panel for each child
 * with their jobs to tap, and a menu along the bottom. The board's other screens open between the
 * two. [Host] is the board it sits on.
 */
internal class KidsHome(ctx: Context, private val store: ConfigStore, private val portrait: Boolean, private val host: Host) :
    KidsView(ctx) {

    interface Host {
        val events: List<EventInstance>
        val canExit: Boolean
        /** Runs the action once the kid's own PIN (if any) has been entered. */
        fun asKid(memberId: String, action: () -> Unit)
        fun openTab(tab: Int)
        fun openEvent(event: EventInstance)
        fun openSettings()
        fun openBook(memberId: String)
        fun add()
        fun speak()
        fun exit()
        fun cheer(member: Member, win: StickerBook.Win, score: StickerBook.Score)
        /** A small celebration for jobs that belong to nobody in particular. */
        fun sparkle(at: View)
        /** Asks for the parents' PIN and a yes before running [action]. */
        fun remove(title: String, what: String, action: () -> Unit)
        fun choose(title: String, choices: List<Pair<String, () -> Unit>>)
        fun read(title: String, body: String)
        fun addChore()
        fun addRoutine()
        fun planMeals()
    }

    private val clock = text("", 80f, weight = 800).apply { maxLines = 1; translationY = -dp(9).toFloat() }
    private val day = text("", 20f, weight = 600).apply { maxLines = 3; gravity = Gravity.CENTER_VERTICAL }
    private val nextTitle = text("", 27f, Color.WHITE).oneLine()
    private val nextTime = text("", 21f, Color.WHITE, 600).apply { maxLines = 1 }
    private val next = row {
        background = rounded(KidsStyle.STRONG, 26)
        setPadding(dp(26), 0, dp(26), 0)
        addView(nextTitle, lp(0, WRAP, 1f))
        addView(nextTime, lp(WRAP, WRAP, left = 14))
    }
    private val dinnerText = text("", 23f).apply { oneLine(); maxWidth = dp(270) }
    private val dinner = column {
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(KidsStyle.SOFT, 26)
        setPadding(dp(24), 0, dp(24), 0)
        addView(text("Dinner", 18f, weight = 600))
        addView(dinnerText)
        setOnClickListener { host.openTab(3) }
    }
    val header: View = if (portrait) column {
        addView(row { addView(clock, lp(WRAP, 80)); addView(day, lp(0, 80, 1f, left = 24)) }, lp(MATCH, 80))
        addView(row { addView(next, lp(0, 80, 1f)); addView(dinner, lp(WRAP, 80, left = 14)) }, lp(MATCH, 80, top = 10))
    } else row {
        addView(clock, lp(WRAP, 80))
        addView(day, lp(WRAP, 80, left = 24))
        addView(next, lp(0, 80, 1f, left = 24))
        addView(dinner, lp(WRAP, 80, left = 18))
    }

    val panels = KidsPanels(ctx, store, portrait, host, null)
    private val menu = row { }
    private val mic = icon(KidsIcons.MIC, KidsStyle.TEXT, 30).apply {
        background = rounded(KidsStyle.SOFT, 33)
        contentDescription = "Speak"
        setOnClickListener { host.speak() }
    }
    val footer: View = row {
        addView(HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(menu) }, lp(0, 68, 1f))
        addView(mic, lp(66, 66, left = 8))
        addView(row {
            background = rounded(KidsStyle.STRONG, 33)
            setPadding(dp(20), 0, dp(28), 0)
            addView(icon(KidsIcons.PLUS, Color.WHITE, 28, 3f), lp(28, 66))
            addView(text("Add", 22f, Color.WHITE), lp(WRAP, WRAP, left = 8))
            contentDescription = "Add"
            setOnClickListener { host.add() }
        }, lp(WRAP, 66, left = 10))
    }

    private fun icon(path: String, color: Int, size: Int, width: Float = 2.4f) =
        picture(IconDrawable(path, color, width)).apply {
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            val pad = dp((66 - size) / 2)
            if (size == 30) setPadding(pad, pad, pad, pad)
        }

    // ------------------------------------------------------------- header

    /** Every minute, and whenever events or the weather change. */
    fun tick() {
        val now = Date()
        val time = DateFormat.getTimeFormat(ctx).format(now).substringBefore(' ') // no room for AM and PM
        if (clock.text.toString() != time) clock.text = time
        day.text = listOfNotNull(SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(now),
            Weather.today(ctx)?.let { (hi, lo, code) ->
                val at = Weather.hourly(ctx, now.time)
                "${Weather.emoji(at?.second ?: code)} ${if (at != null) "${at.first}° now" else Weather.label(ctx)}\nHigh $hi°, low $lo°"
            }).joinToString("\n")
        val ev = host.events.filter { !it.allDay && it.start > now.time }.minByOrNull { it.start }
        val birthday = Birthdays.soon(ctx)
        // A birthday counts down here unless something is coming up today.
        val soon = ev?.takeIf { birthday == null || it.start - now.time < DAY_MS }
        nextTitle.text = soon?.title ?: birthday ?: "Nothing planned"
        nextTime.text = soon?.let { whenText(it.start, now.time, DateFormat.getTimeFormat(ctx).format(Date(it.start))) }.orEmpty()
        if (soon != null) next.setOnClickListener { host.openEvent(soon) }
        else { next.setOnClickListener(null); next.isClickable = false }
        panels.tick()
    }

    fun render(toNow: Boolean = false) {
        meal()
        panels.show(toNow)
    }

    private fun meal() {
        dinner.visibility = if (store.featureEnabled("meals")) View.VISIBLE else View.GONE
        val today = LocalDate.now().toString()
        dinnerText.text = JSONObject(Meals.statusJson(ctx)).getJSONArray("plan").objects()
            .find { it.optString("date") == today && it.optString("slot") == "dinner" }?.optString("text") ?: "Not planned yet"
    }

    // --------------------------------------------------------------- menu

    /** [tab] is the board tab that is open, or -1 for home. */
    fun showMenu(tab: Int) {
        menu.removeAllViews()
        fun item(label: String, path: String, on: Boolean = false, tap: () -> Unit) = menu.addView(row {
            val ink = if (on) Color.WHITE else KidsStyle.TEXT
            background = rounded(if (on) KidsStyle.STRONG else Color.TRANSPARENT, 32)
            setPadding(dp(16), 0, dp(18), 0)
            addView(icon(path, ink, 26), lp(26, 64))
            addView(text(label, 20f, ink), lp(WRAP, WRAP, left = 8))
            contentDescription = label
            isSelected = on
            setOnClickListener { tap() }
        }, lp(WRAP, 64))
        item("Home", KidsIcons.HOME, tab < 0) { host.openTab(-1) }
        item("Calendar", KidsIcons.CALENDAR, tab == 0) { host.openTab(0) }
        for ((n, key, path) in TABS) if (store.featureEnabled(key, default = key != "routines"))
            item(key.replaceFirstChar { it.uppercase() }, path, tab == n) { host.openTab(n) }
        item("Settings", KidsIcons.SETTINGS) { host.openSettings() }
        if (host.canExit) item("Close", KidsIcons.CLOSE) { host.exit() }
        mic.visibility = if (Gemini.isReady(ctx)) View.VISIBLE else View.GONE
    }

    companion object {
        private const val DAY_MS = 24 * 3600_000L
        /** The board's tabs after the calendar: number, feature, icon. */
        private val TABS = listOf(Triple(1, "chores", KidsIcons.STAR), Triple(4, "routines", KidsIcons.ROUTINE),
            Triple(2, "lists", KidsIcons.LIST), Triple(3, "meals", KidsIcons.MEALS))

        /** When something starts, the way you'd say it: [time] is its clock time. */
        fun whenText(start: Long, now: Long, time: String, zone: ZoneId = ZoneId.systemDefault()): String {
            val minutes = (start - now + 59_999) / 60_000
            fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            val days = ChronoUnit.DAYS.between(date(now), date(start))
            return when {
                minutes <= 1 -> "in 1 minute, $time"
                minutes <= 60 -> "in $minutes minutes, $time"
                days == 0L -> "at $time"
                days == 1L -> "tomorrow, $time"
                days < 7 -> SimpleDateFormat("EEEE", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(zone) }
                    .format(Date(start)) + ", $time"
                else -> SimpleDateFormat("d MMM", Locale.getDefault()).apply { timeZone = java.util.TimeZone.getTimeZone(zone) }
                    .format(Date(start)) + ", $time"
            }
        }
    }
}

/** A short list of things to pick from. */
internal class ChoicePopup(ctx: Context) : BoardPopup(ctx) {
    fun show(title: String, choices: List<Pair<String, () -> Unit>>) {
        card.removeAllViews()
        card.addView(text(title, 21f, bold = true), lp(bottom = 12))
        for ((label, pick) in choices) card.addView(button(label, Palette.PILL, Palette.INK) { close(); pick() }, lp(bottom = 8))
        card.addView(button("Cancel", Palette.ACCENT, Color.WHITE) { close() }, lp(top = 4))
        FocusHighlight.enableDpadFocus(card)
        overlay.visibility = View.VISIBLE
    }

    private fun button(label: String, fill: Int, ink: Int, tap: () -> Unit): TextView = text(label, 18f, ink, bold = true).apply {
        gravity = Gravity.CENTER
        minimumHeight = dp(54)
        background = rounded(fill, 27)
        setOnClickListener { tap() }
    }
}
