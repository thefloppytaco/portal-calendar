package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONObject

/** One child's stickers, gems and score, next to what their stars can buy. */
internal class StickerBookOverlay(
    ctx: Context,
    private val portrait: Boolean,
    /** Runs the action once the kid's own PIN (if any) has been entered. */
    private val asKid: (memberId: String, action: () -> Unit) -> Unit,
    /** The reward shop, where a grown-up can say yes. */
    private val openRewards: (memberId: String) -> Unit
) : KidsView(ctx) {
    val overlay = scrim { close() }
    private var memberId = ""

    fun close(): Boolean = (overlay.visibility == View.VISIBLE).also { overlay.visibility = View.GONE }

    fun show(memberId: String) {
        this.memberId = memberId
        render("")
    }

    /** Family data changed, maybe from a phone. */
    fun refresh() { if (overlay.visibility == View.VISIBLE) render("") }

    private fun render(message: String) {
        overlay.removeAllViews()
        val member = Members.byId(ctx, memberId)
        if (member == null) { close(); return }
        val score = Stickers.scores(ctx)[memberId] ?: StickerBook.Score()
        val pace = StickerBook.pace(score.points)
        val level = StickerBook.LEVELS[pace.level].name
        val ink = KidsStyle.INK
        overlay.addView(column {
            background = rounded(KidsStyle.panel(member.color), 40)
            setPadding(dp(28), dp(20), dp(28), dp(24))
            isClickable = true // swallow taps so the scrim doesn't close
            addView(row {
                addView(picture(StickerCheer.levelCoin(memberId, pace.level)), lp(72, 72))
                addView(column {
                    addView(text("${member.name}, $level level", 34f, ink, 800).oneLine())
                    addView(text("${points(score.points)} points. Spending stars won't lower them", 20f, ink, 600).oneLine())
                }, lp(0, WRAP, 1f, left = 18))
                addView(pill("Done", true, 62) { close() }, lp(WRAP, 62, left = 12))
            }, lp(MATCH, WRAP))
            addView(LinearLayout(ctx).apply {
                orientation = if (portrait) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                addView(rewards(message), if (portrait) lp(MATCH, 0, .7f) else lp(330, MATCH))
                addView(stickers(score, pace, level), if (portrait) lp(MATCH, 0, 1f, top = 14) else lp(0, MATCH, 1f, left = 18))
            }, lp(MATCH, 0, 1f, top = 12))
        }, FrameLayout.LayoutParams(MATCH, MATCH).apply { setMargins(dp(36), dp(28), dp(36), dp(28)) })
        overlay.visibility = View.VISIBLE
        FocusHighlight.enableDpadFocus(overlay)
    }

    private fun rewards(message: String) = column {
        val st = JSONObject(Rewards.statusJson(ctx))
        val stars = st.getJSONObject("balances").optInt(memberId)
        val waiting = st.getJSONArray("requests").objects().filter {
            it.optString("memberId") == memberId && it.optString("status") == StarBalance.PENDING }
        val ink = KidsStyle.INK
        addView(text("${stars(stars)} to spend", 23f, ink))
        if (message.isNotEmpty()) addView(text(message, 18f, ink, 600), lp(MATCH, WRAP, top = 6))
        val cards = column {
            fun card(title: String, note: String, more: LinearLayout.() -> Unit) = addView(column {
                background = rounded(Color.WHITE, 26)
                setPadding(dp(18), dp(14), dp(18), dp(14))
                addView(text(title, 21f, ink))
                addView(text(note, 17f, ink, 600))
                more()
            }, lp(MATCH, WRAP, top = 10))
            for (q in waiting) card("${q.optString("icon")} ${q.optString("title")}", "Waiting for a yes") {
                addView(pill("A grown-up can answer", true, 50) { openRewards(memberId) }.apply { textSize = 18f }, lp(WRAP, 50, top = 9))
            }
            val rewards = st.getJSONArray("rewards").objects().sortedBy { it.optInt("cost") }
            for (r in rewards) {
                val cost = r.optInt("cost")
                val enough = stars >= cost
                card("${r.optString("icon")} ${r.optString("title")}",
                    if (enough) "${stars(cost)}, you have enough" else "${stars(cost - maxOf(stars, 0))} to go") {
                    if (enough) addView(pill("Ask", true, 50) { asKid(memberId) { ask(r.optString("id")) } }, lp(WRAP, 50, top = 9))
                    else addView(bar(maxOf(stars, 0) / cost.toFloat(), 0xFFE4DFF0.toInt()), lp(MATCH, 12, top = 9))
                }
            }
            if (rewards.isEmpty()) addView(text("No rewards yet. A grown-up can add some on the phone page.", 18f, ink, 600),
                lp(MATCH, WRAP, top = 10))
        }
        addView(ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(cards) }, lp(MATCH, 0, 1f))
    }

    private fun stars(n: Int) = if (n == 1) "1 star" else "$n stars"

    private fun ask(rewardId: String) = render(runCatching {
        Rewards.mutate(ctx, JSONObject().put("action", "request").put("memberId", memberId).put("rewardId", rewardId))
    }.exceptionOrNull()?.message.orEmpty())

    private fun stickers(score: StickerBook.Score, pace: StickerBook.Pace, level: String) = column {
        val ink = KidsStyle.INK
        background = rounded(0x9EFFFFFF.toInt(), 30)
        setPadding(dp(18), dp(12), dp(18), dp(12))
        addView(row {
            addView(text(if (pace.left > 0) "${points(pace.left)} points to the next ${level.lowercase()} sticker"
                else "Every metal sticker found", 20f, ink).oneLine(), lp(0, WRAP, 1f))
            addView(text("${StickerBook.found(score)} of ${StickerBook.TOTAL} found", 20f, ink))
        })
        addView(bar(pace.progress, Color.WHITE), lp(MATCH, 12, top = 6))
        fun set(name: String, note: String, reached: Boolean, items: List<View>) = addView(row {
            addView(column {
                addView(text(name, 22f, ink, 800))
                addView(text(note, 16f, ink, 600))
            }, lp(118, WRAP))
            for (v in items) addView(v.apply { if (!reached) alpha = .5f }, lp(0, MATCH, 1f, left = 8))
        }, lp(MATCH, 0, 1f, top = 6))
        StickerBook.LEVELS.forEachIndexed { metal, l ->
            val have = pace.earned[metal]
            val reached = score.points >= l.from
            set(l.name, if (reached) "$have of ${StickerBook.PER_LEVEL}" else "from ${points(l.from)}", reached,
                (0 until StickerBook.PER_LEVEL).map { n ->
                    val shape = StickerBook.shape(memberId, n)
                    if (n < have) picture(CoinDrawable(metal, shape), StickerCheer.stickerName(metal, shape))
                    else missing(if (reached) "?" else "", "${l.name} sticker, not found yet")
                })
        }
        set("Gems", "Rare finds", true, StickerBook.GEMS.mapIndexed { n, g ->
            val have = score.gems[n]
            when {
                have == 0 -> missing("?", "${g.name}, not found yet. One job in ${g.odds}")
                have == 1 -> picture(GemDrawable(n), g.name)
                else -> FrameLayout(ctx).apply {
                    contentDescription = "${g.name}, $have"
                    addView(picture(GemDrawable(n)), FrameLayout.LayoutParams(MATCH, MATCH))
                    addView(text("$have", 17f, Color.WHITE, 800).apply {
                        gravity = Gravity.CENTER
                        background = rounded(ink, 14)
                        minWidth = dp(28)
                    }, FrameLayout.LayoutParams(WRAP, dp(28), Gravity.BOTTOM or Gravity.END))
                }
            }
        })
    }

    private fun missing(hint: String, label: String) = FrameLayout(ctx).apply {
        contentDescription = label
        addView(text(hint, 26f, KidsStyle.INK, 800).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(3), KidsStyle.INK, dp(6).toFloat(), dp(5).toFloat())
            }
        }, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.CENTER))
    }
}
