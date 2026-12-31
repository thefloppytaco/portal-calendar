package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** One kid's reward shop on the board: what their stars can buy, and what they've asked for. */
class RewardsOverlay(
    private val ctx: Context,
    /** Runs the action once the kid's own PIN (if any) has been entered. */
    private val asKid: (memberId: String, action: () -> Unit) -> Unit,
    /** Runs the action once the kid-lock PIN (if any) has been entered. */
    private val asParent: (action: () -> Unit) -> Unit
) {
    private var memberId = ""
    private val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    val view: FrameLayout = FrameLayout(ctx).apply {
        setBackgroundColor(Palette.SCRIM)
        visibility = View.GONE
        setOnClickListener { close() }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Palette.CARD, 20)
            setPadding(dp(28), dp(22), dp(28), dp(18))
            isClickable = true // swallow clicks so the scrim doesn't close
            addView(content)
        }
        addView(ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(card) },
            FrameLayout.LayoutParams(dp(520), WRAP, Gravity.CENTER).apply { setMargins(0, dp(20), 0, dp(20)) })
    }

    fun show(memberId: String) {
        this.memberId = memberId
        render("")
        view.visibility = View.VISIBLE
    }

    fun close(): Boolean {
        val was = view.visibility == View.VISIBLE
        view.visibility = View.GONE
        return was
    }

    /** Family data changed, maybe from a phone. */
    fun refresh() { if (view.visibility == View.VISIBLE) render("") }

    private fun act(action: JSONObject) {
        val error = runCatching { Rewards.mutate(ctx, action) }.exceptionOrNull()
        render(error?.message.orEmpty())
    }

    private fun render(message: String) {
        val st = JSONObject(Rewards.statusJson(ctx))
        val stars = st.getJSONObject("balances").optInt(memberId)
        val name = Members.byId(ctx, memberId)?.name ?: return
        content.removeAllViews()
        content.addView(text("$name has $stars ⭐ to spend", 21f, bold = true), lp(bottom = 12))

        for (r in st.getJSONArray("rewards").objects().sortedBy { it.optInt("cost") }) {
            val cost = r.optInt("cost")
            val enough = stars >= cost
            content.addView(row("${r.optString("icon")}  ${r.optString("title")}",
                listOf(button(if (enough) "⭐ $cost" else "$cost ⭐ · ${cost - maxOf(stars, 0)} to go", enough) {
                    if (enough) asKid(memberId) {
                        act(JSONObject().put("action", "request").put("memberId", memberId)
                            .put("rewardId", r.optString("id")))
                    }
                })), lp(bottom = 8))
        }

        val waiting = st.getJSONArray("requests").objects().filter {
            it.optString("memberId") == memberId && it.optString("status") == StarBalance.PENDING
        }
        if (waiting.isNotEmpty())
            content.addView(text("Waiting for a grown-up", 15f, Palette.MUTED), lp(top = 10, bottom = 6))
        for (q in waiting) {
            fun decide(ok: Boolean) = asParent {
                act(JSONObject().put("action", "decide").put("requestId", q.optString("id")).put("ok", ok))
            }
            content.addView(row("${q.optString("icon")}  ${q.optString("title")}",
                listOf(button("No", false) { decide(false) }, button("Yes", true) { decide(true) })), lp(bottom = 8))
        }
        content.addView(text(message, 14f, Palette.ACCENT), lp(top = 4))
        content.addView(button("Close", false) { close() },
            LinearLayout.LayoutParams(WRAP, WRAP).apply { gravity = Gravity.END })
        FocusHighlight.enableDpadFocus(content)
    }

    // ------------------------------------------------------------ helpers

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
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

    private fun button(label: String, strong: Boolean, onTap: () -> Unit) = TextView(ctx).apply {
        text = label
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(if (strong) Color.WHITE else Palette.INK)
        background = rounded(if (strong) Palette.ACCENT else Palette.PILL, 18)
        setPadding(dp(16), dp(9), dp(16), dp(9))
        setOnClickListener { onTap() }
    }

    private fun row(label: String, buttons: List<View>) = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(Palette.CARD_SOFT, 14)
        setPadding(dp(14), dp(8), dp(8), dp(8))
        addView(text(label, 17f), LinearLayout.LayoutParams(0, WRAP, 1f))
        buttons.forEach { addView(it, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(8) }) }
    }

    private companion object { const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT }
}
