package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import kotlin.math.roundToInt

/** Running timers in the sidebar, and the pop-up that starts or changes one. */
class TimersPanel(private val ctx: Context) {
    val strip = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val card = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Palette.CARD, 20)
        setPadding(dp(28), dp(22), dp(28), dp(18))
        isClickable = true
    }
    val overlay = FrameLayout(ctx).apply {
        setBackgroundColor(Palette.SCRIM)
        visibility = View.GONE
        setOnClickListener { close() }
        addView(card, FrameLayout.LayoutParams(dp(520), WRAP, Gravity.CENTER))
    }

    private var timers = emptyList<KitchenTimer>()
    private val clocks = HashMap<String, MutableList<TextView>>()
    private var label = LABELS[0]
    private var minutes = 10
    /** The timer being looked at, or null when starting a new one. */
    private var open: String? = null

    fun close(): Boolean {
        val was = overlay.visibility == View.VISIBLE
        overlay.visibility = View.GONE
        return was
    }

    fun openNew() { open = null; showCard("") }

    /** The list changed, here or from a phone. */
    fun render() {
        timers = Timers.all(ctx)
        clocks.clear()
        strip.removeAllViews()
        for (t in timers) strip.addView(LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            background = rounded(Palette.PILL, 14)
            setPadding(dp(14), 0, dp(14), 0)
            addView(text(if (t.paused) "${t.label} (paused)" else t.label, 15f).apply { maxLines = 1 },
                LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(clock(t, 19f))
            setOnClickListener { open = t.id; showCard("") }
        }, lp(top = 6))
        if (overlay.visibility == View.VISIBLE && open != null) {
            if (timers.any { it.id == open }) showCard("") else close()
        }
        FocusHighlight.enableDpadFocus(strip)
        tick()
    }

    /** Every second. */
    fun tick() {
        val now = System.currentTimeMillis()
        for (t in timers) clocks[t.id]?.forEach { it.text = KitchenTimer.clock(t.remaining(now)) }
    }

    private fun clock(t: KitchenTimer, size: Float) = text("", size, bold = true).apply {
        fontFeatureSettings = "tnum" // digits keep their width, so it doesn't jiggle
        clocks.getOrPut(t.id) { ArrayList() }.add(this)
    }

    private fun act(action: String, minutes: Int = 0, id: String? = null, close: Boolean = false) {
        val o = JSONObject().put("action", action).put("minutes", minutes).put("label", label).put("id", id)
        val error = runCatching { Timers.mutate(ctx, o) }.exceptionOrNull()?.message
        if (error != null) showCard(error) else if (close) close()
    }

    private fun showCard(message: String) {
        card.removeAllViews()
        val t = timers.find { it.id == open }
        if (t == null) {
            card.addView(text("New timer", 21f, bold = true), lp(bottom = 12))
            card.addView(row(LABELS.map { l -> chip(l, l == label) { label = l; showCard("") } }), lp(bottom = 12))
            for (group in LENGTHS.chunked(5)) card.addView(row(group.map { m ->
                chip("$m min", m == minutes) { minutes = m; showCard("") }
            }), lp(bottom = 8))
            card.addView(text(message, 14f, Palette.ACCENT), lp())
            card.addView(row(listOf(chip("Cancel", false) { close() },
                chip("Start", true) { act("start", minutes, close = true) })), lp(top = 4))
        } else {
            card.addView(text(t.label, 21f, bold = true), lp())
            clocks[t.id]?.removeAll { it.textSize > strip.resources.displayMetrics.scaledDensity * 40 }
            card.addView(clock(t, 64f).apply { gravity = Gravity.CENTER }, lp(bottom = 8))
            card.addView(row(listOf(chip("Stop", false) { act("stop", id = t.id) },
                chip(if (t.paused) "Resume" else "Pause", false) { act("pause", id = t.id) },
                chip("+1 min", false) { act("add", 1, t.id) }, chip("+5 min", false) { act("add", 5, t.id) })), lp(bottom = 8))
            card.addView(row(listOf(chip("Close", true) { close() })), lp())
            tick()
        }
        FocusHighlight.enableDpadFocus(card)
        overlay.visibility = View.VISIBLE
    }

    // ------------------------------------------------------------ helpers

    private fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).roundToInt()
    private fun rounded(color: Int, radius: Int) =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun lp(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(top); bottomMargin = dp(bottom) }

    private fun text(s: String, size: Float, color: Int = Palette.INK, bold: Boolean = false) = TextView(ctx).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun chip(label: String, strong: Boolean, onTap: () -> Unit) = text(label, 16f,
        if (strong) Color.WHITE else Palette.INK).apply {
        gravity = Gravity.CENTER
        minimumHeight = dp(48)
        background = rounded(if (strong) Palette.ACCENT else Palette.PILL, 24)
        setOnClickListener { onTap() }
    }

    private fun row(items: List<View>) = LinearLayout(ctx).apply {
        items.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i > 0) leftMargin = dp(8) })
        }
    }

    private companion object {
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        val LABELS = listOf("Cooking", "Homework", "Screen time", "Get ready")
        val LENGTHS = listOf(1, 3, 5, 10, 15, 20, 30, 45, 60, 90)
    }
}
