package com.portal.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * Coloured panels to tap: one for each child with today's jobs, or one for each list. [only] is
 * "chores", "routines" or "lists" for that page; null is the home screen, which shows what
 * Settings says.
 */
internal class KidsPanels(ctx: Context, private val store: ConfigStore, portrait: Boolean, private val host: KidsHome.Host,
                          private val only: String?) : KidsPage(ctx, portrait) {

    private val showing get() = only ?: store.home()

    /** What the last [render] was for, so a later one can tell the day has moved on. */
    private var shownFor = ""

    private class Job(val title: String, val note: String, val done: Boolean, val hold: (() -> Unit)? = null, val tap: (View) -> Unit)
    private class Part(val name: String, val title: String, val faded: Boolean, val jobs: List<Job>)
    /** [score] and [more] sit beside the name; [progress] is the bar under it, described by [left] and [right]. */
    private class Panel(val key: String, val name: String, val color: Int, val left: String, val parts: List<Part>,
                        val score: StickerBook.Score? = null, val right: String = "", val progress: Float? = null,
                        val more: (() -> Unit)? = null, val foot: View? = null)

    private fun part(): String = DayParts.at("%02d:%02d".format(LocalTime.now().hour, LocalTime.now().minute))
    private fun moment() = "${LocalDate.now()} ${part()}"

    fun tick() { if (shownFor.isNotEmpty() && shownFor != moment()) show() }

    /** Shows today's jobs, scrolled to now if the part of the day has changed or [toNow]. */
    fun show(toNow: Boolean = false) = render(keep = !toNow && shownFor == moment())

    /** Leaves the cursor where it was, so things can be added one after another. */
    override fun render(keep: Boolean) {
        val typing = inputs.values.find { it.hasFocus() }
        super.render(keep)
        typing?.takeIf { it.isAttachedToWindow }?.let {
            it.requestFocus()
            (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(it, 0)
        }
    }

    override fun build() {
        shownFor = moment()
        when (only) {
            "chores" -> title("Today's chores", listOf(soft("Add a chore") { host.addChore() }))
            "routines" -> title("Today's routines", listOf(soft("Add a routine") { host.addRoutine() }))
            "lists" -> title("Lists", listOf(input("", "New list") { FamilyLists.mutate(ctx, JSONObject().put("action", "addList").put("name", it)) }
                .apply { layoutParams = lp(280, 56) }))
        }
        val shown = when (showing) {
            "lists" -> lists()
            "calendar" -> emptyList() // the calendar is shown instead
            else -> children()
        }
        val box = column { }
        view.addView(box, lp(MATCH, 0, 1f, top = if (only == null) 0 else 12))
        if (shown.isEmpty()) box.addView(text(when (showing) {
            "lists" -> "No lists yet.\nTap " + if (only == null) "Add to start one." else "New list to start one."
            "chores" -> "No chores yet.\nTap Add for the first one."
            else -> "Nothing to do today.\nTap Add for a chore or routine."
        }, 30f).apply { gravity = Gravity.CENTER }, lp(MATCH, MATCH))
        else tile(box, shown.map { panel(it) }, if (portrait) { if (shown.size <= 3) 1 else 2 } else if (shown.size <= 4) shown.size else (shown.size + 1) / 2, 18)
        if (only != null && only != "lists" && shown.any { p -> p.parts.any { it.jobs.isNotEmpty() } })
            view.addView(text("Hold a job down to remove it.", 17f, weight = 600).apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP, top = 6))
    }

    private fun children(): List<Panel> {
        val home = showing
        val today = LocalDate.now()
        val weekday = today.dayOfWeek.value % 7 + 1
        val now = part()
        val chores = JSONObject(Chores.statusJson(ctx))
        val routines = JSONObject(Routines.statusJson(ctx))
        fun ticked(o: JSONObject) = o.getJSONArray("doneToday").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        val choresDone = ticked(chores)
        val routinesDone = ticked(routines)
        val allChores = if (home != "routines" && store.featureEnabled("chores")) chores.getJSONArray("chores").objects() else emptyList()
        val allRoutines = if (home != "chores" && store.featureEnabled("routines", default = false))
            routines.getJSONArray("items").objects() else emptyList()
        val scores = Stickers.scores(ctx)
        val family = Members.all(ctx)
        val known = family.map { it.id }.toSet()
        fun owner(o: JSONObject) = o.optString("memberId").takeIf { it in known } ?: ""

        /** Everything for one person, as pairs of the part of the day and the job. */
        fun jobs(member: Member?): List<Pair<String, Job>> {
            val id = member?.id ?: ""
            return allRoutines.filter { owner(it) == id && Routines.isDueOn(it, "$today", weekday) }.map { o ->
                val done = o.optString("id") in routinesDone
                DayParts.ofRoutine(o.optString("section"), o.optString("start")) to Job(title(o, "✅"),
                    if (done) "Done" else Routines.timeRange(ctx, o), done, hold(o, member, "Remove this routine?") {
                        Routines.mutate(ctx, JSONObject().put("action", "deleteItem").put("itemId", o.optString("id"))) }) {
                    tick(member, it, done, StickerBook.ROUTINE) {
                        Routines.mutate(ctx, JSONObject().put("action", "toggle").put("itemId", o.optString("id"))) }
                }
            } + allChores.filter { owner(it) == id && Chores.isDueOn(it, "$today", weekday) }.map { o ->
                val done = o.optString("id") in choresDone
                val by = Routines.clock(ctx, o.optString("alarmEnd"))
                DayParts.ofChore(o.optString("alarmStart"), o.optString("alarmEnd")) to Job(title(o, "⭐"),
                    (if (done) "Done, 1 star" else "Chore, 1 star" + if (by.isEmpty()) "" else ", by $by") +
                        if (only != null && o.has("turnIds")) ", takes turns" else "", done,
                    hold(o, if (o.has("turnIds")) null else member, "Remove this chore?") {
                        Chores.mutate(ctx, JSONObject().put("action", "deleteChore").put("choreId", o.optString("id"))) }) {
                    tick(member, it, done, StickerBook.CHORE) {
                        Chores.mutate(ctx, JSONObject().put("action", "toggle").put("choreId", o.optString("id"))) }
                }
            }
        }

        return (family.map { it as Member? } + null).mapNotNull { member ->
            val id = member?.id ?: ""
            val mine = jobs(member)
            if (mine.isEmpty() && (member == null || (allChores + allRoutines).none { owner(it) == id })) return@mapNotNull null
            val left = mine.count { (part, job) -> !job.done && (part == now || part == DayParts.ANYTIME) }
            val score = member?.let { scores[it.id] ?: StickerBook.Score() }
            val pace = score?.let { StickerBook.pace(it.points) }
            val stars = chores.getJSONObject("stars").optInt(id)
            val goal = chores.getJSONObject("goals").optInt(id, Chores.DEFAULT_GOAL).coerceAtLeast(1)
            val finished = mine.count { it.second.done }
            val (words, next, progress) = when {
                only == "chores" && member != null -> Triple("$stars of $goal stars this week", if (stars >= goal) "Goal reached!" else "",
                    minOf(1f, stars.toFloat() / goal))
                only == "routines" && mine.isNotEmpty() -> Triple("$finished of ${mine.size} done", "", finished.toFloat() / mine.size)
                else -> Triple(if (mine.isEmpty()) "Nothing to do today" else if (left == 0) "All done for now!" else if (left == 1) "1 job left" else "$left jobs left",
                    if (pace != null && pace.left > 0) "${points(pace.left)} to next sticker" else "", pace?.progress)
            }
            Panel(id, member?.name ?: "Anyone", member?.color ?: 0xFFCDBFF2.toInt(), words,
                DayParts.order(now).mapNotNull { part ->
                    mine.filter { it.first == part }.map { it.second }.takeIf { it.isNotEmpty() }?.let {
                        Part(part, if (part == DayParts.ANYTIME) "Any time" else part.replaceFirstChar { c -> c.uppercase() },
                            part != now && part != DayParts.ANYTIME, it) }
                }, score, next, progress)
        }
    }

    /** Holding a job down removes it, on its own page but not on the home screen. */
    private fun hold(o: JSONObject, member: Member?, ask: String, remove: () -> Unit): (() -> Unit)? = if (only == null) null else ({
        host.remove(ask, o.optString("title") + if (member == null) "" else " (${member.name})", remove) })

    private fun title(o: JSONObject, plain: String) =
        o.optString("icon").let { if (it.isEmpty() || it == plain) "" else "$it " } + o.optString("title")

    private fun tick(member: Member?, at: View, done: Boolean, worth: Int, toggle: () -> Unit) = host.asKid(member?.id ?: "") {
        val before = member?.let { Stickers.scores(ctx)[it.id] } ?: StickerBook.Score()
        if (runCatching(toggle).isFailure || done) return@asKid
        if (!store.choreEffects()) return@asKid
        if (member == null) return@asKid host.sparkle(at)
        val after = Stickers.scores(ctx)[member.id] ?: return@asKid
        host.cheer(member, StickerBook.win(before, after, after.points - before.points > worth), after)
    }

    private fun lists(): List<Panel> = JSONObject("{\"l\":${FamilyLists.json(ctx)}}").getJSONArray("l").objects().mapIndexed { n, l ->
        val id = l.optString("id")
        fun change(action: String, key: String = "", value: String = "") =
            FamilyLists.mutate(ctx, JSONObject().put("action", action).put("listId", id).apply { if (key.isNotEmpty()) put(key, value) })
        val items = l.optJSONArray("items")?.objects().orEmpty()
        val (done, open) = items.partition { it.optBoolean("done") }
        fun part(title: String, items: List<JSONObject>) = Part(title, title, false, items.map { i ->
            Job(i.optString("text"), "", i.optBoolean("done"), if (only == null) null else ({
                host.remove("Remove this from ${l.optString("name")}?", i.optString("text")) { change("deleteItem", "itemId", i.optString("id")) }
            })) { runCatching { change("toggleItem", "itemId", i.optString("id")) } }
        })
        val byAisle = l.optString("shopId").isNotEmpty()
        Panel(id, l.optString("name"), LIST_COLORS[n % LIST_COLORS.size], if (items.isEmpty()) "Nothing here yet" else if (open.isEmpty()) "All done" else "${open.size} left",
            (if (byAisle) open.groupBy { it.optString("aisle") }.map { (aisle, some) -> part(aisle, some) } else listOf(part("", open))) + part("", done),
            right = if (byAisle) l.optString("shop") else "",
            more = if (only == null) null else ({
                host.choose(l.optString("name"), listOf("Remove what's done" to { runCatching { change("clearDone") }; Unit }) +
                    Aisles.shops(ctx).map { s -> (if (s.id == l.optString("shopId")) "\u2713 " else "") + "Sort by aisle: ${s.name}" to
                        { runCatching { change("followShop", "shopId", if (s.id == l.optString("shopId")) "" else s.id) }; Unit } } +
                    ("Delete this list" to { host.remove("Delete this list?", l.optString("name")) { change("deleteList") } }))
            }),
            foot = if (only == null) null else input(id, "Add an item") { change("addItem", "text", it) })
    }

    /** Kept between renders, so a sync in the background doesn't lose what's being typed. */
    private val inputs = HashMap<String, EditText>()

    private fun input(key: String, hint: String, add: (String) -> Unit): EditText = inputs.getOrPut(key) {
        EditText(ctx).apply {
            this.hint = hint
            textSize = 21f
            typeface = KidsStyle.font(ctx, 600)
            setTextColor(KidsStyle.INK)
            setHintTextColor(0xB3231942.toInt())
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            background = rounded(if (key.isEmpty()) 0xFFEFEBF7.toInt() else 0xB3FFFFFF.toInt(), 28)
            setPadding(dp(22), 0, dp(22), 0)
            setOnEditorActionListener { _, _, _ ->
                val typed = text.toString().trim()
                if (typed.isNotEmpty() && runCatching { add(typed) }.isSuccess) setText("")
                true
            }
        }
    }.also { (it.parent as? ViewGroup)?.removeView(it) }

    private fun panel(p: Panel): View = column {
        val ink = KidsStyle.INK
        background = rounded(KidsStyle.panel(p.color), 36)
        setPadding(dp(22), dp(18), dp(22), 0)
        val pace = p.score?.let { StickerBook.pace(it.points) }
        addView(row {
            addView(text(p.name, 44f, ink, 800).apply {
                maxLines = 1
                setAutoSizeTextTypeUniformWithConfiguration(20, 44, 2, android.util.TypedValue.COMPLEX_UNIT_SP)
                gravity = Gravity.CENTER_VERTICAL
            }, lp(0, 58, 1f))
            if (p.score != null && pace != null) addView(row {
                background = rounded(Color.WHITE, 28)
                setPadding(dp(7), 0, dp(18), 0)
                addView(picture(StickerCheer.levelCoin(p.key, pace.level)), lp(44, 44))
                addView(text(points(p.score.points), 26f, ink), lp(WRAP, WRAP, left = 9))
                contentDescription = "${p.name}, ${points(p.score.points)} points, " +
                    "${StickerBook.LEVELS[pace.level].name} level. See stickers and rewards"
                setOnClickListener { host.openBook(p.key) }
            }, lp(WRAP, 56, left = 10))
            p.more?.let { more -> addView(round(KidsIcons.MORE, "${p.name}: more") { more() }.apply { background = rounded(0x99FFFFFF.toInt(), 28) }, lp(56, 56, left = 10)) }
        }, lp(MATCH, WRAP))
        addView(row {
            addView(text(p.left, 21f, ink).oneLine(), lp(0, WRAP, 1f))
            if (p.right.isNotEmpty()) addView(text(p.right, 18f, ink).oneLine(), lp(WRAP, WRAP, left = 8))
        }, lp(MATCH, WRAP, top = 4))
        if (p.progress != null) addView(bar(p.progress, 0x99FFFFFF.toInt()), lp(MATCH, 12, top = 6))

        var nowHeading: View? = null
        val list = column {
            setPadding(0, dp(16), 0, dp(40))
            for (part in p.parts) {
                if (part.title.isNotEmpty()) addView(text(part.title, 20f, ink).also { if (part.name == part()) nowHeading = it },
                    lp(MATCH, WRAP, top = 6))
                for (job in part.jobs) addView(job(job, part.faded), lp(MATCH, WRAP, top = 12))
            }
        }
        addView(scroller(p.key, list) { nowHeading?.let { (it.top - dp(40)).coerceAtLeast(0) } ?: 0 }, lp(MATCH, 0, 1f, top = 4))
        p.foot?.let { addView(it, lp(MATCH, 56, top = 8)); setPadding(dp(22), dp(18), dp(22), dp(18)) }
    }

    private fun job(j: Job, faded: Boolean): View = row {
        val ink = KidsStyle.INK
        background = rounded(if (faded || j.done) 0x73FFFFFF else Color.WHITE, 26)
        minimumHeight = dp(84)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        addView(FrameLayout(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(4), ink)
                setColor(if (j.done) ink else Color.TRANSPARENT)
            }
            if (j.done) addView(picture(IconDrawable(KidsIcons.TICK, Color.WHITE, 3.6f)),
                FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
        }, lp(48, 48))
        addView(column {
            addView(text(j.title, 26f, ink).apply { setLineSpacing(0f, .9f) })
            if (j.note.isNotEmpty()) addView(text(j.note, 18f, ink, 600))
        }, lp(0, WRAP, 1f, left = 16))
        contentDescription = listOf(j.title, j.note, if (j.done) "done" else "not done").filter { it.isNotEmpty() }.joinToString(", ")
        setOnClickListener { v ->
            // A second tap before the screen catches up would undo the first.
            v.isClickable = false
            v.postDelayed({ v.isClickable = true }, 700)
            j.tap(v)
        }
        j.hold?.let { hold -> setOnLongClickListener { hold(); true } }
    }

    private companion object {
        val LIST_COLORS = listOf(0xFF9FE0B5, 0xFFFFC44D, 0xFF7CC6FA, 0xFFFFA3C7, 0xFFCDBFF2).map { it.toInt() }
    }
}
