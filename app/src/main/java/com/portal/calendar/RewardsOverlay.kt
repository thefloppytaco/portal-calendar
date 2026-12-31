package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject

/** One kid's reward shop on the board: what their stars can buy, and what they've asked for. */
class RewardsOverlay(
    ctx: Context,
    /** Runs the action once the kid's own PIN (if any) has been entered. */
    private val asKid: (memberId: String, action: () -> Unit) -> Unit,
    /** Runs the action once the kid-lock PIN (if any) has been entered. */
    private val asParent: (action: () -> Unit) -> Unit
) : BoardPopup(ctx) {
    private var memberId = ""
    fun show(memberId: String) {
        this.memberId = memberId
        render("")
        overlay.visibility = View.VISIBLE
    }

    /** Family data changed, maybe from a phone. */
    fun refresh() { if (isOpen) render("") }

    private fun act(action: JSONObject) {
        val error = runCatching { Rewards.mutate(ctx, action) }.exceptionOrNull()
        render(error?.message.orEmpty())
    }

    private fun render(message: String) {
        val st = JSONObject(Rewards.statusJson(ctx))
        val stars = st.getJSONObject("balances").optInt(memberId)
        val name = Members.byId(ctx, memberId)?.name ?: return
        card.removeAllViews()
        card.addView(text("$name has $stars ⭐ to spend", 21f, bold = true), lp(bottom = 12))

        for (r in st.getJSONArray("rewards").objects().sortedBy { it.optInt("cost") }) {
            val cost = r.optInt("cost")
            val enough = stars >= cost
            card.addView(row("${r.optString("icon")}  ${r.optString("title")}",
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
            card.addView(text("Waiting for a grown-up", 15f, Palette.MUTED), lp(top = 10, bottom = 6))
        for (q in waiting) {
            fun decide(ok: Boolean) = asParent {
                act(JSONObject().put("action", "decide").put("requestId", q.optString("id")).put("ok", ok))
            }
            card.addView(row("${q.optString("icon")}  ${q.optString("title")}",
                listOf(button("No", false) { decide(false) }, button("Yes", true) { decide(true) })), lp(bottom = 8))
        }
        card.addView(text(message, 14f, Palette.ACCENT), lp(top = 4))
        card.addView(button("Close", false) { close() },
            LinearLayout.LayoutParams(WRAP, WRAP).apply { gravity = Gravity.END })
        FocusHighlight.enableDpadFocus(card)
    }

    // ------------------------------------------------------------ helpers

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

}
