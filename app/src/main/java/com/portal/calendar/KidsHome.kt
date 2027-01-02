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

    val panels = column { }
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

    /** What the last [render] was for, so a later one can tell the day has moved on. */
    private var shownFor = ""
    private val scrolls = HashMap<String, ScrollView>()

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
        if (shownFor.isNotEmpty() && shownFor != moment()) render()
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

    // ------------------------------------------------------------- panels

    private class Job(val title: String, val note: String, val done: Boolean, val tap: (View) -> Unit)
    private class Part(val name: String, val title: String, val faded: Boolean, val jobs: List<Job>)
    private class Panel(val key: String, val name: String, val color: Int, val left: String, val parts: List<Part>,
                        val score: StickerBook.Score? = null)

    private fun part(): String = DayParts.at("%02d:%02d".format(LocalTime.now().hour, LocalTime.now().minute))
    private fun moment() = "${LocalDate.now()} ${part()}"

    /** Shows today's jobs. Keeps each panel where it was scrolled to, unless the part of the day changed or [toNow]. */
    fun render(toNow: Boolean = false) {
        meal()
        val shown = when (store.home()) {
            "lists" -> lists()
            "calendar" -> emptyList() // the board's own calendar is shown instead
            else -> children()
        }
        val keep = if (toNow || shownFor != moment()) emptyMap() else scrolls.mapValues { it.value.scrollY }
        shownFor = moment()
        scrolls.clear()
        panels.removeAllViews()
        if (shown.isEmpty()) {
            panels.addView(text(if (store.home() == "lists") "No lists yet.\nTap Add to start one." else
                "Nothing to do today.\nTap Add for a chore or routine.", 30f).apply { gravity = Gravity.CENTER }, lp(MATCH, MATCH))
            return
        }
        val rows = if (portrait) { if (shown.size <= 3) 1 else 2 } else if (shown.size <= 4) shown.size else (shown.size + 1) / 2
        shown.chunked(rows).forEachIndexed { r, group ->
            panels.addView(LinearLayout(ctx).apply {
                group.forEachIndexed { i, p -> addView(panel(p, keep[p.key]), lp(0, MATCH, 1f, left = if (i > 0) 18 else 0)) }
                if (group.size < rows) addView(View(ctx), lp(0, MATCH, (rows - group.size).toFloat(), left = 18))
            }, lp(MATCH, 0, 1f, top = if (r > 0) 18 else 0))
        }
        FocusHighlight.enableDpadFocus(panels)
    }

    private fun children(): List<Panel> {
        val home = store.home()
        val today = LocalDate.now()
        val weekday = today.dayOfWeek.value % 7 + 1
        val now = part()
        val chores = JSONObject(Chores.statusJson(ctx))
        val routines = JSONObject(Routines.statusJson(ctx))
        fun ticked(o: JSONObject) = o.getJSONArray("doneToday").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        val choresDone = ticked(chores)
        val routinesDone = ticked(routines)
        val allChores = if (home != "routines" && store.featureEnabled("chores")) chores.getJSONArray("chores").objects() else emptyList()
        val allRoutines = if (home != "chores" && store.featureEnabled("routines", default = false))
            routines.getJSONArray("items").objects() else emptyList()
        val scores = Stickers.scores(ctx)
        val family = Members.all(ctx)
        val known = family.map { it.id }.toSet()
        fun owner(o: JSONObject) = o.optString("memberId").takeIf { it in known } ?: ""

        /** Everything for one person, as pairs of the part of the day and the job. */
        fun jobs(member: Member?): List<Pair<String, Job>> {
            val id = member?.id ?: ""
            return allRoutines.filter { owner(it) == id && Routines.isDueOn(it, "$today", weekday) }.map { o ->
                val done = o.optString("id") in routinesDone
                DayParts.ofRoutine(o.optString("section"), o.optString("start")) to Job(title(o, "✅"),
                    if (done) "Done" else Routines.timeRange(ctx, o), done) {
                    tick(member, it, done, StickerBook.ROUTINE) {
                        Routines.mutate(ctx, JSONObject().put("action", "toggle").put("itemId", o.optString("id"))) }
                }
            } + allChores.filter { owner(it) == id && Chores.isDueOn(it, "$today", weekday) }.map { o ->
                val done = o.optString("id") in choresDone
                val by = Routines.clock(ctx, o.optString("alarmEnd"))
                DayParts.ofChore(o.optString("alarmStart"), o.optString("alarmEnd")) to Job(title(o, "⭐"),
                    if (done) "Done, 1 star" else "Chore, 1 star" + if (by.isEmpty()) "" else ", by $by", done) {
                    tick(member, it, done, StickerBook.CHORE) {
                        Chores.mutate(ctx, JSONObject().put("action", "toggle").put("choreId", o.optString("id"))) }
                }
            }
        }

        return (family.map { it as Member? } + null).mapNotNull { member ->
            val id = member?.id ?: ""
            val mine = jobs(member)
            if (mine.isEmpty() && (member == null || (allChores + allRoutines).none { owner(it) == id })) return@mapNotNull null
            val left = mine.count { (part, job) -> !job.done && (part == now || part == DayParts.ANYTIME) }
            Panel(id, member?.name ?: "Anyone", member?.color ?: 0xFFCDBFF2.toInt(),
                if (mine.isEmpty()) "Nothing to do today" else if (left == 0) "All done for now!" else if (left == 1) "1 job left" else "$left jobs left",
                DayParts.order(now).mapNotNull { part ->
                    mine.filter { it.first == part }.map { it.second }.takeIf { it.isNotEmpty() }?.let {
                        Part(part, if (part == DayParts.ANYTIME) "Any time" else part.replaceFirstChar { c -> c.uppercase() },
                            part != now && part != DayParts.ANYTIME, it) }
                }, member?.let { scores[it.id] ?: StickerBook.Score() })
        }
    }

    private fun title(o: JSONObject, plain: String) =
        o.optString("icon").let { if (it.isEmpty() || it == plain) "" else "$it " } + o.optString("title")

    private fun tick(member: Member?, at: View, done: Boolean, worth: Int, toggle: () -> Unit) = host.asKid(member?.id ?: "") {
        val before = member?.let { Stickers.scores(ctx)[it.id] } ?: StickerBook.Score()
        if (runCatching(toggle).isFailure || done) return@asKid
        if (!store.choreEffects()) return@asKid
        if (member == null) return@asKid host.sparkle(at)
        val after = Stickers.scores(ctx)[member.id] ?: return@asKid
        host.cheer(member, StickerBook.win(before, after, after.points - before.points > worth), after)
    }

    private fun lists(): List<Panel> = JSONObject("{\"l\":${FamilyLists.json(ctx)}}").getJSONArray("l").objects().mapIndexed { n, l ->
        val items = l.optJSONArray("items")?.objects().orEmpty()
        val left = items.count { !it.optBoolean("done") }
        Panel(l.optString("id"), l.optString("name"), LIST_COLORS[n % LIST_COLORS.size], if (left == 0) "All done" else "$left left",
            listOf(Part("", "", false, items.map { i ->
                Job(i.optString("text"), "", i.optBoolean("done")) {
                    runCatching { FamilyLists.mutate(ctx, JSONObject().put("action", "toggleItem")
                        .put("listId", l.optString("id")).put("itemId", i.optString("id"))) }
                }
            })))
    }

    private fun panel(p: Panel, scrollTo: Int?): View = column {
        val ink = KidsStyle.INK
        background = rounded(KidsStyle.panel(p.color), 36)
        setPadding(dp(22), dp(18), dp(22), 0)
        val pace = p.score?.let { StickerBook.pace(it.points) }
        addView(row {
            addView(text(p.name, 44f, ink, 800).apply {
                maxLines = 1
                setAutoSizeTextTypeUniformWithConfiguration(20, 44, 2, android.util.TypedValue.COMPLEX_UNIT_SP)
                gravity = Gravity.CENTER_VERTICAL
            }, lp(0, 58, 1f))
            if (p.score != null && pace != null) addView(row {
                background = rounded(Color.WHITE, 28)
                setPadding(dp(7), 0, dp(18), 0)
                addView(picture(StickerCheer.levelCoin(p.key, pace.level)), lp(44, 44))
                addView(text(points(p.score.points), 26f, ink), lp(WRAP, WRAP, left = 9))
                contentDescription = "${p.name}, ${points(p.score.points)} points, " +
                    "${StickerBook.LEVELS[pace.level].name} level. See stickers and rewards"
                setOnClickListener { host.openBook(p.key) }
            }, lp(WRAP, 56, left = 10))
        }, lp(MATCH, WRAP))
        addView(row {
            addView(text(p.left, 21f, ink).oneLine(), lp(0, WRAP, 1f))
            if (pace != null && pace.left > 0) addView(text("${points(pace.left)} to next sticker", 18f, ink).oneLine(), lp(WRAP, WRAP, left = 8))
        }, lp(MATCH, WRAP, top = 4))
        if (pace != null) addView(bar(pace.progress, 0x99FFFFFF.toInt()), lp(MATCH, 12, top = 6))

        var nowHeading: View? = null
        val list = column {
            setPadding(0, dp(16), 0, dp(40))
            for (part in p.parts) {
                if (part.title.isNotEmpty()) addView(text(part.title, 20f, ink).also { if (part.name == part()) nowHeading = it },
                    lp(MATCH, WRAP, top = 6))
                for (job in part.jobs) addView(job(job, part.faded), lp(MATCH, WRAP, top = 12))
            }
        }
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(52))
            addView(list)
        }
        scrolls[p.key] = scroll
        scroll.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                if (b == t) return
                scroll.removeOnLayoutChangeListener(this)
                scroll.scrollTo(0, scrollTo ?: nowHeading?.let { (it.top - dp(40)).coerceAtLeast(0) } ?: 0)
            }
        })
        addView(scroll, lp(MATCH, 0, 1f, top = 4))
    }

    private fun job(j: Job, faded: Boolean): View = row {
        val ink = KidsStyle.INK
        background = rounded(if (faded || j.done) 0x73FFFFFF else Color.WHITE, 26)
        minimumHeight = dp(84)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        addView(FrameLayout(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(4), ink)
                setColor(if (j.done) ink else Color.TRANSPARENT)
            }
            if (j.done) addView(picture(IconDrawable(KidsIcons.TICK, Color.WHITE, 3.6f)),
                FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
        }, lp(48, 48))
        addView(column {
            addView(text(j.title, 26f, ink).apply { setLineSpacing(0f, .9f) })
            if (j.note.isNotEmpty()) addView(text(j.note, 18f, ink, 600))
        }, lp(0, WRAP, 1f, left = 16))
        contentDescription = listOf(j.title, j.note, if (j.done) "done" else "not done").filter { it.isNotEmpty() }.joinToString(", ")
        setOnClickListener { v ->
            // A second tap before the screen catches up would undo the first.
            v.isClickable = false
            v.postDelayed({ v.isClickable = true }, 700)
            j.tap(v)
        }
    }

    companion object {
        private const val DAY_MS = 24 * 3600_000L
        /** The board's tabs after the calendar: number, feature, icon. */
        private val TABS = listOf(Triple(1, "chores", KidsIcons.STAR), Triple(4, "routines", KidsIcons.ROUTINE),
            Triple(2, "lists", KidsIcons.LIST), Triple(3, "meals", KidsIcons.MEALS))
        private val LIST_COLORS = listOf(0xFF9FE0B5, 0xFFFFC44D, 0xFF7CC6FA, 0xFFFFA3C7, 0xFFCDBFF2).map { it.toInt() }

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
