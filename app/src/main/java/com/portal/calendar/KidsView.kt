package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** Shared building blocks of the kids' home screen and its pop-ups. */
internal abstract class KidsView(protected val ctx: Context) {
    protected fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).roundToInt()

    protected fun rounded(color: Int, radius: Int) =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    protected fun text(s: String, size: Float, color: Int = KidsStyle.TEXT, weight: Int = 700) = TextView(ctx).apply {
        text = s
        textSize = size
        setTextColor(color)
        includeFontPadding = false
        typeface = KidsStyle.font(ctx, weight)
    }

    protected fun TextView.oneLine() = apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }

    protected fun picture(d: Drawable, label: String? = null) = ImageView(ctx).apply {
        setImageDrawable(d)
        contentDescription = label
        if (label == null) importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    protected fun row(build: LinearLayout.() -> Unit) =
        LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false; build() }

    protected fun column(build: LinearLayout.() -> Unit) =
        LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; build() }

    /** [w] and [h] in dp, or MATCH / WRAP. */
    protected fun lp(w: Int, h: Int, weight: Float = 0f, left: Int = 0, top: Int = 0) = LinearLayout.LayoutParams(
        if (w > 0) dp(w) else w, if (h > 0) dp(h) else h, weight).apply { leftMargin = dp(left); topMargin = dp(top) }

    protected fun pill(label: String, strong: Boolean, height: Int = 56, onTap: () -> Unit) =
        text(label, 20f, if (strong) Color.WHITE else KidsStyle.INK).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(height)
            background = rounded(if (strong) KidsStyle.INK else Color.WHITE, height / 2)
            setPadding(dp(26), 0, dp(26), 0)
            setOnClickListener { onTap() }
        }

    /** How far along something is, from 0 to 1. */
    protected fun bar(progress: Float, track: Int) = FrameLayout(ctx).apply {
        background = rounded(track, 6)
        addView(LinearLayout(ctx).apply {
            if (progress > 0) addView(View(ctx).apply { background = rounded(KidsStyle.INK, 6) },
                LinearLayout.LayoutParams(0, MATCH, progress))
            weightSum = 1f
        }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** Fills [box] with [views], [across] to a row. */
    protected fun tile(box: LinearLayout, views: List<View>, across: Int, gap: Int = 14) {
        views.chunked(across).forEachIndexed { r, group ->
            box.addView(LinearLayout(ctx).apply {
                group.forEachIndexed { i, v -> addView(v, lp(0, MATCH, 1f, left = if (i > 0) gap else 0)) }
                if (group.size < across) addView(View(ctx), lp(0, MATCH, (across - group.size).toFloat(), left = gap))
            }, lp(MATCH, 0, 1f, top = if (r > 0) gap else 0))
        }
    }

    /** Covers the screen and closes when tapped. */
    protected fun scrim(onTap: () -> Unit) = FrameLayout(ctx).apply {
        setBackgroundColor(0x99231942.toInt())
        visibility = View.GONE
        setOnClickListener { onTap() }
    }

    protected companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}

internal fun points(n: Int): String = "%,d".format(n)
