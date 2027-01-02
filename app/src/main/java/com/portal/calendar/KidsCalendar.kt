package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** The calendar by day (a panel for each person), week or month. */
internal class KidsCalendar(ctx: Context, private val store: ConfigStore, portrait: Boolean, private val host: KidsHome.Host) :
    KidsPage(ctx, portrait) {

    private var mode = firstView()
    private var at = LocalDate.now()
    private val month = column { }
    private var monthHeight = 0

    init {
        // How many events fit in a day depends on the room there is.
        month.addOnLayoutChangeListener { _, _, t, _, b, _, _, _, _ ->
            if (b - t != monthHeight) { monthHeight = b - t; month.post { if (mode == MONTH) fillMonth() } }
        }
    }

    /** The board's fourth view, a two-week plan, isn't one of these. */
    private fun firstView() = store.defaultView().takeIf { it <= MONTH } ?: WEEK

    /** The day being looked at, if it's just one. */
    val shownDay get() = at.takeIf { mode == DAY }

    override fun reset() { mode = firstView(); at = LocalDate.now() }

    private fun show(view: Int, day: LocalDate = at) { mode = view; at = day; render() }

    override fun build() {
        family = Members.all(ctx)
        val step: (Int) -> Unit = { n ->
            show(mode, when (mode) { DAY -> at.plusDays(n.toLong()); WEEK -> at.plusWeeks(n.toLong()); else -> at.withDayOfMonth(1).plusMonths(n.toLong()) })
        }
        title(when (mode) {
            DAY -> say("EEEE d MMMM", at)
            WEEK -> weekName(firstDay())
            else -> say("LLLL yyyy", at)
        }, steps("Today", step) { show(mode, LocalDate.now()) } + row {
            background = rounded(KidsStyle.SOFT, 28)
            for ((i, name) in listOf("Day", "Week", "Month").withIndex()) addView(text(name, 20f, if (i == mode) Color.WHITE else KidsStyle.TEXT).apply {
                gravity = Gravity.CENTER
                if (i == mode) background = rounded(KidsStyle.STRONG, 28)
                isSelected = i == mode
                setPadding(dp(24), 0, dp(24), 0)
                setOnClickListener { show(i) }
            }, lp(WRAP, 56))
        })
        when (mode) {
            DAY -> view.addView(column { people().let { tile(this, it, if (portrait) 2 else if (it.size <= 5) it.size else (it.size + 1) / 2) } }, lp(MATCH, 0, 1f, top = 12))
            WEEK -> view.addView(week((0L..6).map { firstDay().plusDays(it) }.map { day ->
                val weather = Weather.daily(ctx, "$day")?.let { "${Weather.emoji(it.third)} ${it.first}°" }.orEmpty()
                Day(day, weather, on(day).map { e -> card(time(e, day, short = true), e.title, paint(e)) { host.openEvent(e) } }) { show(DAY, day) }
            }), lp(MATCH, 0, 1f, top = 12))
            else -> { view.addView(month, lp(MATCH, 0, 1f, top = 8)); fillMonth() }
        }
    }

    private fun firstDay() = weekStart(at, store.weekStartResolved())

    private fun on(day: LocalDate): List<EventInstance> {
        val from = midnight(day)
        val to = midnight(day.plusDays(1))
        return host.events.filter { it.start < to && maxOf(it.end, it.start + 1) > from }
            .sortedWith(compareByDescending<EventInstance> { it.allDay }.thenBy { it.start })
    }

    private fun time(e: EventInstance, day: LocalDate, short: Boolean = false): String {
        fun clock(ms: Long) = DateFormat.getTimeFormat(ctx).format(Date(ms))
        val before = e.start < midnight(day)
        val after = e.end > midnight(day.plusDays(1))
        return when {
            e.allDay || before && after -> "All day"
            before -> "Until ${clock(e.end)}"
            short || e.end <= e.start -> clock(e.start)
            after -> "From ${clock(e.start)}"
            else -> "${clock(e.start)} to ${clock(e.end)}"
        }
    }

    private fun midnight(day: LocalDate) = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private var family = emptyList<Member>()

    private fun owners(e: EventInstance) = whose(e.title, e.feedName, family.map { it.name })

    /** The person's colour, or the calendar's when it isn't about anyone in particular. */
    private fun paint(e: EventInstance) = KidsStyle.panel(owners(e).singleOrNull()?.let { family[it].color } ?: e.color)

    private fun people(): List<View> {
        val events = on(at)
        return (family.map { it as Member? } + null).mapIndexed { i, member ->
            val mine = events.filter { e -> owners(e).let { if (member == null) it.isEmpty() else i in it } }
            column {
                background = rounded(member?.let { KidsStyle.panel(it.color) } ?: EVERYONE, 32)
                setPadding(dp(18), dp(16), dp(18), 0)
                addView(text(member?.name ?: "Everyone", 32f, KidsStyle.INK, 800).oneLine(), lp(MATCH, WRAP, left = 4))
                addView(scroller("$at ${member?.id}", column {
                    setPadding(0, dp(10), 0, dp(24))
                    if (mine.isEmpty()) addView(text("Nothing planned", 20f, KidsStyle.INK, 600), lp(MATCH, WRAP, left = 4))
                    mine.forEachIndexed { n, e ->
                        addView(column {
                            background = rounded(Color.WHITE, 22)
                            setPadding(dp(16), dp(12), dp(16), dp(12))
                            addView(text(e.title, 24f, KidsStyle.INK).apply { setLineSpacing(0f, .92f) })
                            addView(text(time(e, at), 18f, KidsStyle.INK, 600))
                            e.location?.takeIf { it.isNotBlank() }?.let { addView(text(it, 16f, KidsStyle.INK, 600).oneLine()) }
                            setOnClickListener { host.openEvent(e) }
                        }, lp(MATCH, WRAP, top = if (n > 0) 10 else 0))
                    }
                }, fade = 30), lp(MATCH, 0, 1f))
            }
        }
    }

    private fun fillMonth() {
        month.removeAllViews()
        val first = at.withDayOfMonth(1)
        val from = weekStart(first, store.weekStartResolved())
        val weeks = ((first.toEpochDay() - from.toEpochDay()).toInt() + first.lengthOfMonth() + 6) / 7
        month.addView(LinearLayout(ctx).apply {
            for (i in 0L..6) addView(text(say("EEE", from.plusDays(i)), 17f).apply { gravity = Gravity.CENTER }, lp(0, WRAP, 1f))
        }, lp(MATCH, 24))
        val most = (((monthHeight - dp(24)) / weeks - dp(6 + 8 + 24)) / dp(25)).coerceIn(1, 9)
        for (w in 0 until weeks) month.addView(LinearLayout(ctx).apply {
            for (d in 0..6) addView(monthDay(from.plusDays(w * 7L + d), first, most), lp(0, MATCH, 1f, left = if (d > 0) 6 else 0))
        }, lp(MATCH, 0, 1f, top = if (w > 0) 6 else 4))
        FocusHighlight.enableDpadFocus(month)
    }

    private fun monthDay(day: LocalDate, first: LocalDate, most: Int) = column {
        val events = on(day)
        val today = day == LocalDate.now()
        background = rounded(dayFill(day, quiet = day.month != first.month), 14)
        setPadding(dp(6), dp(4), dp(6), dp(4))
        addView(text("${day.dayOfMonth}", 17f, if (today) Color.WHITE else KidsStyle.TEXT, 800).apply {
            gravity = Gravity.CENTER
            minimumWidth = dp(24)
            setPadding(dp(6), 0, dp(6), 0)
            if (today) background = rounded(KidsStyle.STRONG, 12)
        }, lp(WRAP, 24))
        fun line(s: String, fill: Int, ink: Int) = addView(text(s, 15f, ink, 600).oneLine().apply {
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(fill, 7)
            setPadding(dp(6), 0, dp(6), 0)
        }, lp(MATCH, 22, top = 3))
        val shown = if (events.size > most) most - 1 else events.size
        for (e in events.take(shown)) line(e.title, paint(e), KidsStyle.INK)
        if (shown < events.size) line(if (shown == 0) "${events.size} events" else "${events.size - shown} more", Color.TRANSPARENT, KidsStyle.TEXT)
        contentDescription = say("EEEE d MMMM", day) + ", ${events.size} " + if (events.size == 1) "event" else "events"
        setOnClickListener { show(DAY, day) }
    }

    companion object {
        private const val DAY = 0
        private const val WEEK = 1
        private const val MONTH = 2
        private const val EVERYONE = 0xFFCDBFF2.toInt()

        /**
         * Which of [names] an event is about, by position: anyone its title mentions, or the person
         * its calendar is named after. Empty means it's for everyone.
         */
        fun whose(title: String, calendar: String, names: List<String>): List<Int> = names.indices.filter { names[it].isNotBlank() }.let { all -> all.filter {
            Regex("(?<![\\p{L}\\p{N}])${Regex.escape(names[it].trim())}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
                .containsMatchIn(title)
        }.ifEmpty { all.filter { names[it].trim().equals(calendar.trim(), ignoreCase = true) } } }
    }
}

/** The week's meals. */
internal class KidsMeals(ctx: Context, private val store: ConfigStore, portrait: Boolean, private val host: KidsHome.Host) :
    KidsPage(ctx, portrait) {

    private var weeks = 0L
    override fun reset() { weeks = 0 }

    override fun build() {
        val first = weekStart(LocalDate.now(), store.weekStartResolved()).plusWeeks(weeks)
        val controls = steps("This week", { weeks += it; render() }) { weeks = 0; render() }
        title("Meals, ${weekName(first)}", if (Gemini.isReady(ctx)) listOf(soft("Plan with AI") { host.planMeals() }) + controls else controls)
        val plan = Meals.planForWeek(ctx)
        view.addView(week((0L..6).map { first.plusDays(it) }.map { day ->
            val meals = plan["$day"].orEmpty()
            Day(day, "", SLOTS.mapNotNull { (slot, color) ->
                val meal = meals[slot] ?: return@mapNotNull null
                val name = slot.replaceFirstChar { it.uppercase() }
                card(name, meal.optString("text"), color) {
                    val recipe = Meals.recipe(ctx, meal.optString("recipeId"))
                    if (recipe == null) host.read(meal.optString("text"), "Planned for $name")
                    else host.read(recipe.optString("title"), listOf(recipe.optString("ingredients"), recipe.optString("steps"))
                        .filter { it.isNotEmpty() }.joinToString("\n\n").ifEmpty { "No details yet. Add them on the page." })
                }
            }.ifEmpty { listOf(text("Not planned", 17f, weight = 600).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) }) }, null)
        }), lp(MATCH, 0, 1f, top = 12))
    }

    private companion object {
        val SLOTS = listOf("breakfast" to 0xFFFFC44D, "lunch" to 0xFF9FE0B5, "dinner" to 0xFF7CC6FA, "snack" to 0xFFFFA3C7)
            .map { (slot, c) -> slot to c.toInt() }
    }
}
