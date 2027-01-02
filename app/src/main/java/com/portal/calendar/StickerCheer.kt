package com.portal.calendar

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import kotlin.math.PI
import kotlin.math.cos

/** The whole screen celebrates a finished job for a few seconds. Tap to close. */
internal class StickerCheer(ctx: Context) : KidsView(ctx) {
    val overlay = FrameLayout(ctx).apply { visibility = View.GONE; setOnClickListener { close() } }
    private var turn = 0
    private val hide = Runnable { close() }

    fun close(): Boolean = (overlay.visibility == View.VISIBLE).also {
        overlay.removeCallbacks(hide)
        overlay.visibility = View.GONE
        overlay.removeAllViews() // also stops the confetti
    }

    fun show(member: Member, win: StickerBook.Win, score: StickerBook.Score) {
        close()
        val name = member.name
        val pace = StickerBook.pace(score.points)
        val metal = StickerBook.LEVELS[pace.level].name
        val gem = win.gem >= 0
        val ink = if (gem) Color.WHITE else KidsStyle.INK
        val title = when {
            gem -> "$name found a gem!"
            win.level >= 0 -> "$metal level, $name!"
            win.sticker >= 0 -> "New sticker, $name!"
            win.partDone -> "All done, $name!"
            else -> listOf("Well done, $name!", "Wow, $name!", "High five, $name!", "You did it, $name!")[turn % 4]
        }
        val line = when {
            gem -> StickerBook.GEMS[win.gem].let { "${it.name}. Only 1 job in ${points(it.odds)} has one" }
            win.level >= 0 -> "You finished the ${StickerBook.LEVELS[win.metal].name.lowercase()} set"
            win.sticker >= 0 -> stickerName(win.metal, StickerBook.shape(member.id, win.sticker))
            else -> "${win.points} points"
        }
        val sum = "${points(score.points)} points" +
            (if (pace.left > 0) ", ${points(pace.left)} to the next ${metal.lowercase()} sticker" else "") +
            if (gem && win.sticker >= 0) ", and a new sticker too" else ""
        val picture = picture(when {
            gem -> GemDrawable(win.gem)
            win.level < 0 && win.sticker >= 0 -> CoinDrawable(win.metal, StickerBook.shape(member.id, win.sticker))
            else -> levelCoin(member.id, pace.level)
        })
        val big = gem || win.level >= 0 || win.partDone
        overlay.setBackgroundColor(if (gem) KidsStyle.INK else KidsStyle.panel(member.color))
        overlay.contentDescription = "$title $line"
        overlay.addView(Confetti(ctx, turn % 3, if (big) 60 else 36, if (gem) COLORS.drop(1) else COLORS), FrameLayout.LayoutParams(MATCH, MATCH))
        overlay.addView(column {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(picture, lp(270, 270))
            addView(text(title, 84f, ink, 800).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                setAutoSizeTextTypeUniformWithConfiguration(28, 84, 2, android.util.TypedValue.COMPLEX_UNIT_SP)
            }, lp(MATCH, 112, top = 10))
            addView(text(line, 34f, ink).apply { gravity = Gravity.CENTER }, lp(WRAP, WRAP))
            addView(text(sum, 25f, KidsStyle.INK).apply {
                gravity = Gravity.CENTER
                background = rounded(Color.WHITE, 30)
                setPadding(dp(30), dp(14), dp(30), dp(14))
            }, lp(WRAP, WRAP, top = 22))
        }, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER).apply { leftMargin = dp(30); rightMargin = dp(30) })
        overlay.visibility = View.VISIBLE
        if (ValueAnimator.areAnimatorsEnabled()) picture.apply {
            scaleX = 0f; scaleY = 0f; rotation = -25f
            animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(750).setInterpolator(OvershootInterpolator(2f)).start()
        }
        overlay.announceForAccessibility(overlay.contentDescription)
        overlay.postDelayed(hide, if (big) 6000 else 4000)
        turn++
    }

    companion object {
        /** White first, as it is left out behind white lettering. */
        private val COLORS = listOf(0xFFFFFFFF, 0xFFFF6B5E, 0xFF3B5BDB, 0xFFFFF2B8, 0xFF8C6BE8).map { it.toInt() }
        fun levelCoin(memberId: String, level: Int) = CoinDrawable(level, StickerBook.shape(memberId, 0))
        fun stickerName(metal: Int, shape: Int) =
            "${StickerBook.LEVELS[metal].name} ${StickerShapes.ALL[shape].name.lowercase()}"
    }

    /** Falls, bursts out or rises, then rests where it lands. */
    private class Confetti(ctx: Context, private val style: Int, private val count: Int, private val colors: List<Int>) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val unit = resources.displayMetrics.density
        private val ease = DecelerateInterpolator(2f)
        private var time = TOTAL
        private val animator = ValueAnimator.ofFloat(0f, TOTAL).apply {
            duration = TOTAL.toLong()
            interpolator = null
            addUpdateListener { time = it.animatedValue as Float; invalidate() }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (ValueAnimator.areAnimatorsEnabled()) { time = 0f; animator.start() }
        }

        override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }

        override fun onDraw(c: Canvas) {
            for (n in 0 until count) {
                val t = ease.getInterpolation(((time - n % 5 * 60) / (900 + n % 7 * 150)).coerceIn(0f, 1f))
                val x = (n * 37 + 5) % 100 / 100f * width
                val y = (n * 53 + 11) % 100 / 100f * height
                val w = (14 + n % 4 * 5) * unit
                c.save()
                when (style) {
                    0 -> c.translate(x, y - height * (1 - t))
                    1 -> c.translate(width / 2f + (x - width / 2f) * t, height / 2f + (y - height / 2f) * t)
                    else -> c.translate(x, y + height * (1 - t))
                }
                c.rotate(n * 47 % 180 * t)
                // Turning over as it moves.
                c.scale(1f, .3f + .7f * kotlin.math.abs(cos(t * 3 * PI)).toFloat())
                paint.color = colors[n % colors.size]
                if (n % 3 == 0) c.drawRoundRect(-w / 2, -w * .85f, w / 2, w * .85f, 4 * unit, 4 * unit, paint)
                else c.drawCircle(0f, 0f, w / 2, paint)
                c.restore()
            }
        }

        private companion object {
            const val TOTAL = 2100f
        }
    }
}
