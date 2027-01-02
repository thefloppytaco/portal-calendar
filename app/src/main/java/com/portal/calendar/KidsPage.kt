package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One screen between the kids' header and menu. Rebuilt by each [render]. */
internal abstract class KidsPage(ctx: Context, protected val portrait: Boolean) : KidsView(ctx) {
    val view: LinearLayout = column { }
    private val scrolls = HashMap<String, ScrollView>()
    private var kept = emptyMap<String, Int>()

    protected abstract fun build()

    /** Back to today. */
    open fun reset() {}

    /** Keeps each list where it was scrolled to, unless [keep] is false. */
    open fun render(keep: Boolean = true) {
        kept = if (keep) scrolls.mapValues { it.value.scrollY } else emptyMap()
        scrolls.clear()
        view.removeAllViews()
        build()
        FocusHighlight.enableDpadFocus(view)
    }

    /** A list that scrolls and fades at its edges, opening at [start] the first time [key] is shown. */
    protected fun scroller(key: String, content: View, fade: Int = 52, start: () -> Int = { 0 }) = ScrollView(ctx).apply {
        isVerticalScrollBarEnabled = false
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(dp(fade))
        addView(content)
        scrolls[key] = this
        val to = kept[key]
        addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                if (b == t) return
                removeOnLayoutChangeListener(this)
                scrollTo(0, to ?: start())
            }
        })
    }

    /** The page's name with its [controls], which go underneath in portrait. */
    protected fun title(name: String, controls: List<View>) {
        val label = text(name, 34f, weight = 800).apply {
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
            setAutoSizeTextTypeUniformWithConfiguration(18, 34, 2, TypedValue.COMPLEX_UNIT_SP)
        }
        val row = row { for ((i, c) in controls.withIndex()) addView(c, lp(c.layoutParams?.width ?: WRAP, 56, left = if (i > 0) 10 else 0)) }
        if (portrait) {
            view.addView(label, lp(MATCH, 46))
            if (controls.isNotEmpty()) view.addView(row, lp(MATCH, 56, top = 6))
        } else view.addView(row { addView(label, lp(0, 56, 1f)); addView(row, lp(WRAP, 56, left = 16)) }, lp(MATCH, 56))
    }

    protected fun soft(label: String, onTap: () -> Unit): TextView = text(label, 20f).apply {
        gravity = Gravity.CENTER
        background = rounded(KidsStyle.SOFT, 28)
        setPadding(dp(24), 0, dp(24), 0)
        setOnClickListener { onTap() }
    }

    protected fun round(path: String, label: String, onTap: () -> Unit) = FrameLayout(ctx).apply {
        background = rounded(KidsStyle.SOFT, 28)
        contentDescription = label
        layoutParams = lp(56, 56)
        addView(picture(IconDrawable(path, KidsStyle.TEXT, 3f)), FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        setOnClickListener { onTap() }
    }

    protected fun steps(now: String, move: (Int) -> Unit, toNow: () -> Unit): List<View> = listOf(
        round(KidsIcons.BACK, "Earlier") { move(-1) }, soft(now, toNow), round(KidsIcons.FORWARD, "Later") { move(1) })

    /** One day of a week: [open] is for tapping its name. */
    protected class Day(val date: LocalDate, val note: String, val items: List<View>, val open: (() -> Unit)?)

    /** Seven columns, or seven rows in portrait. */
    protected fun week(days: List<Day>): View = if (portrait) scroller("${days[0].date}", column {
        for (d in days) addView(row {
            gravity = Gravity.TOP
            background = rounded(dayFill(d.date), 26)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            minimumHeight = dp(92)
            addView(dayName(d), lp(150, WRAP))
            addView(column { d.items.forEachIndexed { i, v -> addView(v, lp(MATCH, WRAP, top = if (i > 0) 8 else 0)) } },
                lp(0, WRAP, 1f, left = 10))
        }, lp(MATCH, WRAP, top = if (d === days[0]) 0 else 10))
    }) else LinearLayout(ctx).apply {
        for (d in days) addView(column {
            background = rounded(dayFill(d.date), 26)
            setPadding(dp(8), dp(8), dp(8), 0)
            addView(dayName(d), lp(MATCH, WRAP))
            addView(scroller("${d.date}", column {
                setPadding(0, dp(8), 0, dp(20))
                d.items.forEachIndexed { i, v -> addView(v, lp(MATCH, WRAP, top = if (i > 0) 8 else 0)) }
            }, fade = 24), lp(MATCH, 0, 1f))
        }, lp(0, MATCH, 1f, left = if (d === days[0]) 0 else 10))
    }

    private fun dayName(d: Day) = column {
        val ink = if (d.date == LocalDate.now()) Color.WHITE else KidsStyle.TEXT
        gravity = Gravity.CENTER
        if (d.date == LocalDate.now()) background = rounded(KidsStyle.STRONG, 20)
        minimumHeight = dp(60)
        addView(row {
            gravity = Gravity.CENTER
            addView(text(say("EEE", d.date), 20f, ink, 600))
            addView(text("${d.date.dayOfMonth}", 30f, ink, 800), lp(WRAP, WRAP, left = 8))
        })
        if (d.note.isNotEmpty()) addView(text(d.note, 16f, ink, 600).apply { gravity = Gravity.CENTER })
        contentDescription = say("EEEE d MMMM", d.date)
        d.open?.let { tap -> setOnClickListener { tap() } }
    }

    protected fun dayFill(date: LocalDate, quiet: Boolean = false) = when {
        date == LocalDate.now() -> if (Palette.dark) 0xFF3A3358.toInt() else 0xFFDCD2F7.toInt()
        quiet -> if (Palette.dark) KidsStyle.PAGE else 0xFFFAF9FC.toInt()
        else -> if (Palette.dark) Palette.CARD else 0xFFF1EEF8.toInt()
    }

    /** A coloured card with a small line above a bigger one. */
    protected fun card(small: String, big: String, fill: Int, onTap: () -> Unit) = column {
        background = rounded(fill, 18)
        setPadding(dp(11), dp(9), dp(11), dp(9))
        addView(text(small, 16f, KidsStyle.INK, 600))
        addView(text(big, 19f, KidsStyle.INK).apply { setLineSpacing(0f, .92f) })
        setOnClickListener { onTap() }
    }

    companion object {
        fun say(pattern: String, date: LocalDate): String = date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

        fun weekName(first: LocalDate) = first.plusDays(6).let { last ->
            (if (first.month == last.month) "${first.dayOfMonth}" else say("d MMMM", first)) + " to " + say("d MMMM", last) }

        /** The first day of the week [date] is in. [start] counts from 1 for Sunday, as [java.util.Calendar] does. */
        fun weekStart(date: LocalDate, start: Int): LocalDate =
            date.minusDays(((date.dayOfWeek.value % 7 + 1 - start + 7) % 7).toLong())
    }
}
