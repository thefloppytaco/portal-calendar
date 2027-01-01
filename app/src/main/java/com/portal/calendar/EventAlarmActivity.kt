package com.portal.calendar

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Date

/** Full-screen list of what is due, grouped by kind, with one Stop and one Snooze button for all of it. */
class EventAlarmActivity : Activity() {

    private lateinit var list: LinearLayout
    private lateinit var clock: TextView
    private val onChange: () -> Unit = {
        if (EventAlarmService.ringing) {
            showDue()
            clock.text = DateFormat.getTimeFormat(this).format(Date())
        } else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        setContentView(buildUi())
        EventAlarmService.listener = onChange
        onChange()
    }

    // Not onStart/onStop: the board's onResume runs before our onStop, and must see us as covered.
    override fun onResume() {
        super.onResume()
        visible = true
    }

    override fun onPause() {
        visible = false
        super.onPause()
    }

    override fun onDestroy() {
        if (EventAlarmService.listener === onChange) EventAlarmService.listener = null
        super.onDestroy()
    }

    /** Only Stop or Snooze ends the alarm. */
    override fun onBackPressed() {}

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun line(string: String, size: Float) = TextView(this).apply {
        text = string
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }

    private fun showDue() {
        list.removeAllViews()
        for ((kind, items) in EventAlarmService.due.groupBy { it.kind }.toSortedMap()) {
            if (kind.heading.isNotEmpty())
                list.addView(line(kind.heading, 22f).apply { setPadding(0, dp(20), 0, 0) })
            for (item in items) list.addView(line(item.title, 40f).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(0, dp(4), 0, dp(4))
            })
        }
    }

    private fun button(label: String, solid: Boolean, onTap: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = if (solid) 32f else 26f
        setTextColor(if (solid) Palette.ACCENT else Color.WHITE)
        background = GradientDrawable().apply {
            if (solid) setColor(Color.WHITE) else setStroke(dp(3), Color.WHITE)
            cornerRadius = dp(48).toFloat()
        }
        setOnClickListener { onTap() }
    }

    private fun buildUi(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Palette.ACCENT)
            setPadding(dp(40), dp(32), dp(40), dp(40))
        }
        clock = line("", 24f)
        col.addView(clock)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        // The list scrolls in whatever room Stop leaves, so Stop is always on screen.
        col.addView(ScrollView(this).apply {
            isFillViewport = true
            isScrollbarFadingEnabled = false // shows there is more below
            addView(list)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            .apply { setMargins(0, dp(8), 0, dp(24)) })
        val stop = button("Stop", solid = true) { EventAlarmService.stop(this) }
        val minutes = EventAlarmSettings.load(this).snoozeMinutes
        val snooze = button("Snooze $minutes min", solid = false) { EventAlarm.snooze(this) }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        for (b in listOf(snooze, stop)) row.addView(b,
            LinearLayout.LayoutParams(dp(320), dp(96)).apply { setMargins(dp(12), 0, dp(12), 0) })
        col.addView(row)
        stop.requestFocus() // OK on a remote stops it (Portal TV)
        return col
    }

    companion object {
        private var visible = false

        fun intent(ctx: Context): Intent = Intent(ctx, EventAlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Brings the Stop screen (back) to the front; does nothing when it's already there. */
        fun showIfRinging(ctx: Context) {
            if (EventAlarmService.ringing && !visible) runCatching { ctx.startActivity(intent(ctx)) }
        }
    }
}
