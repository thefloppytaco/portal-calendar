package com.portal.calendar

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/** A card in the middle of the board, closed by tapping outside it. */
abstract class BoardPopup(protected val ctx: Context) {
    protected val card = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Palette.CARD, 20)
        setPadding(dp(28), dp(22), dp(28), dp(18))
        isClickable = true // swallow clicks so the scrim doesn't close
    }
    val overlay = FrameLayout(ctx).apply {
        setBackgroundColor(Palette.SCRIM)
        visibility = View.GONE
        setOnClickListener { close() }
        addView(ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(card) },
            FrameLayout.LayoutParams(dp(520), WRAP, Gravity.CENTER).apply { setMargins(0, dp(20), 0, dp(20)) })
    }
    protected val isOpen get() = overlay.visibility == View.VISIBLE

    /** False if it wasn't open. */
    fun close(): Boolean = isOpen.also { overlay.visibility = View.GONE }

    protected fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).roundToInt()

    protected fun rounded(color: Int, radius: Int) =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    protected fun lp(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(top); bottomMargin = dp(bottom) }

    protected fun text(s: String, size: Float, color: Int = Palette.INK, bold: Boolean = false) = TextView(ctx).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    protected companion object { const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT }
}
