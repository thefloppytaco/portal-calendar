package com.portal.calendar

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Date

/** Full-screen name of what is due, with one big Stop button. */
class EventAlarmActivity : Activity() {

    private lateinit var title: TextView
    private lateinit var clock: TextView
    private val onChange: () -> Unit = {
        if (EventAlarmService.ringing) {
            title.text = EventAlarmService.titles.joinToString("\n")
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

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onStop() {
        visible = false
        super.onStop()
    }

    override fun onDestroy() {
        if (EventAlarmService.listener === onChange) EventAlarmService.listener = null
        super.onDestroy()
    }

    /** Only Stop ends the alarm. */
    override fun onBackPressed() {}

    private fun buildUi(): View {
        fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Palette.ACCENT)
            setPadding(dp(40), dp(40), dp(40), dp(40))
        }
        clock = TextView(this).apply {
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        col.addView(clock)
        title = TextView(this).apply {
            textSize = 48f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(12), 0, dp(40))
        }
        col.addView(title)
        val stop = Button(this).apply {
            text = "Stop"
            isAllCaps = false
            textSize = 32f
            setTextColor(Palette.ACCENT)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(48).toFloat()
            }
            setOnClickListener { EventAlarmService.stop(this@EventAlarmActivity) }
        }
        col.addView(stop, LinearLayout.LayoutParams(dp(320), dp(96)))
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
