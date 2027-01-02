package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/** The board's settings in the kids' style. The board fills in [qr], [address] and [version]. */
internal class KidsSettings(ctx: Context, private val store: ConfigStore, portrait: Boolean,
                            slider: (android.widget.TextView) -> View, sync: () -> Unit) : KidsView(ctx) {
    val qr = ImageView(ctx)
    val address = text("", 20f)
    val version = text("", 16f, weight = 600)
    val overlay: FrameLayout = scrim { close() }
    private val choices = column { }
    private val columns = if (portrait) 3 else 5

    private fun close() { overlay.visibility = View.GONE }

    init {
        val card = column {
            background = rounded(if (Palette.dark) Palette.CARD else Color.WHITE, 40)
            setPadding(dp(36), dp(28), dp(36), dp(24))
            isClickable = true // a tap on the card isn't a tap outside it
            addView(row {
                addView(text("Settings", 38f, weight = 800), lp(0, WRAP, 1f))
                addView(strong("Done") { close() }, lp(WRAP, 62))
            }, lp(MATCH, WRAP))
            addView(text("What Home shows", 26f), lp(MATCH, WRAP, top = 14))
            addView(text("The clock, next event and dinner always stay at the top.", 20f, weight = 600), lp(MATCH, WRAP, top = 2))
            addView(choices, lp(MATCH, WRAP, top = 14))

            val phone = row {
                addView(qr, lp(150, 150))
                addView(column {
                    addView(text("More settings on your phone", 24f))
                    addView(address, lp(MATCH, WRAP, top = 4))
                    addView(text("Scan the code or open the address to add Google and iCloud calendars.", 17f, weight = 600), lp(MATCH, WRAP, top = 4))
                }, lp(0, WRAP, 1f, left = 20))
            }
            val percent = text("${Math.round(store.uiScale() * 100)}%", 20f)
            val rest = column {
                addView(row { addView(text("Display size", 24f), lp(0, WRAP, 1f)); addView(percent) }, lp(MATCH, WRAP))
                addView(slider(percent), lp(MATCH, 48, top = 4))
                addView(row {
                    addView(quiet("Sync now") { close(); sync() }, lp(0, 56, 1f))
                    addView(quiet("Classic board") { pick(ConfigStore.CLASSIC) }, lp(0, 56, 1f, left = 10))
                }, lp(MATCH, 56, top = 8))
            }
            if (portrait) { addView(phone, lp(MATCH, WRAP, top = 22)); addView(rest, lp(MATCH, WRAP, top = 18)) }
            else addView(row { addView(phone, lp(0, WRAP, 1.2f)); addView(rest, lp(0, WRAP, 1f, left = 36)) }, lp(MATCH, WRAP, top = 22))
            addView(version.apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP, top = 14))
        }
        overlay.addView(ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(card) },
            FrameLayout.LayoutParams(minOf(dp(1120), ctx.resources.displayMetrics.widthPixels - dp(32)), WRAP, Gravity.CENTER)
                .apply { topMargin = dp(16); bottomMargin = dp(16) })
        show()
    }

    private fun strong(label: String, tap: () -> Unit) = text(label, 22f, Color.WHITE).apply {
        gravity = Gravity.CENTER
        background = rounded(KidsStyle.STRONG, 31)
        setPadding(dp(34), 0, dp(34), 0)
        setOnClickListener { tap() }
    }

    private fun quiet(label: String, tap: () -> Unit) = text(label, 20f).oneLine().apply {
        gravity = Gravity.CENTER
        background = rounded(KidsStyle.SOFT, 28)
        setPadding(dp(12), 0, dp(12), 0)
        setOnClickListener { tap() }
    }

    private fun pick(home: String) {
        store.setHome(home)
        show()
        App.instance.notifyConfigChanged()
    }

    /** Marks the current choice. */
    fun show() {
        choices.removeAllViews()
        NOTES.chunked(columns).forEachIndexed { r, group ->
            choices.addView(LinearLayout(ctx).apply {
                group.forEachIndexed { i, (id, note) -> addView(choice(id, note), lp(0, MATCH, 1f, left = if (i > 0) 14 else 0)) }
                if (group.size < columns) addView(android.widget.Space(ctx), lp(0, MATCH, (columns - group.size).toFloat(), left = 14))
            }, lp(MATCH, WRAP, top = if (r > 0) 14 else 0))
        }
    }

    private fun choice(id: String, note: String) = column {
        val on = id == store.home()
        val name = ConfigStore.HOMES.first { it.first == id }.second
        // Light in the dark theme too, so the tick stands out.
        background = rounded(if (on) 0xFFFFC44D.toInt() else 0xFFEFEBF7.toInt(), 28)
        setPadding(dp(18), dp(16), dp(18), dp(16))
        minimumHeight = dp(170)
        addView(FrameLayout(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(4), KidsStyle.INK)
                setColor(if (on) KidsStyle.INK else Color.TRANSPARENT)
            }
            if (on) addView(picture(IconDrawable(KidsIcons.TICK, Color.WHITE, 3.6f)), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        }, lp(44, 44))
        addView(View(ctx), lp(1, 0, 1f))
        addView(text(name, 24f, KidsStyle.INK).apply { setLineSpacing(0f, .9f) }, lp(MATCH, WRAP, top = 12))
        addView(text(note, 17f, KidsStyle.INK, 600), lp(MATCH, WRAP, top = 4))
        contentDescription = "$name. $note"
        isSelected = on
        setOnClickListener { pick(id) }
    }

    private companion object {
        val NOTES = listOf("both" to "Everything each child has to do", "chores" to "Jobs that earn stars", "routines" to "Daily habits",
            "lists" to "Shopping, to do and more", "calendar" to "Day, week or month")
    }
}
