package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Things kids can spend their chore stars on. A kid asks, which holds the stars, and a
 * parent approves or declines. Spending never touches the weekly goal, which counts
 * stars earned.
 *
 * [Chores] forgets completions after 60 days, so their stars move to [BANK] first.
 */
object Rewards {
    private const val FILE = "rewards.json"
    private const val REQUESTS = "reward_requests.json"
    private const val BANK = "star_bank.json"
    val FILES = listOf(FILE, REQUESTS, BANK)

    private const val KEEP_MS = 60L * 24 * 3600 * 1000

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    private fun balances(ctx: Context): Map<String, Int> = StarBalance.of(
        Data.readArray(ctx, BANK).objects().associate { it.optString("memberId") to it.optInt("stars") },
        Chores.starLog(ctx),
        Data.readArray(ctx, REQUESTS).objects().map {
            StarBalance.Spend(it.optString("memberId"), it.optInt("cost"), it.optString("status"))
        })

    /** Adds to the running totals; [stars] may be negative. */
    fun bank(ctx: Context, stars: Map<String, Int>) {
        if (stars.isEmpty()) return
        Data.mutate(ctx, BANK) { arr ->
            for ((id, n) in stars) {
                val o = arr.objects().firstOrNull { it.optString("memberId") == id }
                    ?: JSONObject().put("memberId", id).also { arr.put(it) }
                o.put("stars", o.optInt("stars") + n)
            }
        }
    }

    fun statusJson(ctx: Context): String {
        val balances = JSONObject()
        balances(ctx).forEach { (id, n) -> balances.put(id, n) }
        return JSONObject().put("rewards", Data.readArray(ctx, FILE))
            .put("requests", Data.readArray(ctx, REQUESTS)).put("balances", balances)
            .put("members", JSONArray(Members.publicJson(ctx))).toString()
    }

    @Synchronized
    fun mutate(ctx: Context, action: JSONObject): String {
        when (action.getString("action")) {
            "addReward" -> {
                val title = action.getString("title").trim()
                if (title.isEmpty()) throw IllegalArgumentException("the reward needs a name")
                Data.mutate(ctx, FILE) { it.put(JSONObject()
                    .put("id", UUID.randomUUID().toString()).put("title", title)
                    .put("icon", action.optString("icon").ifEmpty { "🎁" })
                    .put("cost", action.getInt("cost").coerceIn(1, 999))) }
            }
            "deleteReward" -> Data.mutate(ctx, FILE) { arr ->
                for (i in arr.length() - 1 downTo 0)
                    if (arr.getJSONObject(i).optString("id") == action.getString("rewardId")) arr.remove(i)
            }
            "request" -> {
                val member = Members.byId(ctx, action.getString("memberId"))
                    ?: throw IllegalArgumentException("that person isn't in the family any more")
                val reward = Data.readArray(ctx, FILE).objects()
                    .firstOrNull { it.optString("id") == action.getString("rewardId") }
                    ?: throw IllegalArgumentException("that reward is gone")
                val cost = reward.getInt("cost")
                val have = balances(ctx)[member.id] ?: 0
                if (have < cost) throw IllegalArgumentException("${member.name} needs ${cost - have} more ⭐")
                // The title and cost are copied, so changing the reward later can't change this.
                Data.mutate(ctx, REQUESTS) { it.put(JSONObject()
                    .put("id", UUID.randomUUID().toString()).put("memberId", member.id)
                    .put("title", reward.optString("title")).put("icon", reward.optString("icon"))
                    .put("cost", cost).put("at", System.currentTimeMillis())
                    .put("status", StarBalance.PENDING)) }
            }
            "decide" -> Data.mutate(ctx, REQUESTS) { arr ->
                arr.objects().firstOrNull {
                    it.optString("id") == action.getString("requestId") &&
                        it.optString("status") == StarBalance.PENDING
                }?.put("status", if (action.getBoolean("ok")) StarBalance.APPROVED else StarBalance.DECLINED)
                tidy(ctx, arr)
            }
            else -> throw IllegalArgumentException("unknown action")
        }
        FamilySync.pushIfSpoke(ctx, "rewards", action.toString())
        App.instance.notifyDataChanged()
        return statusJson(ctx)
    }

    /** Old decided requests leave the log; what was spent on them moves to the bank. */
    private fun tidy(ctx: Context, arr: JSONArray) {
        val cut = System.currentTimeMillis() - KEEP_MS
        val spent = HashMap<String, Int>()
        for (i in arr.length() - 1 downTo 0) {
            val o = arr.getJSONObject(i)
            if (o.optString("status") == StarBalance.PENDING || o.optLong("at") > cut) continue
            if (o.optString("status") == StarBalance.APPROVED)
                spent.merge(o.optString("memberId"), -o.optInt("cost"), Int::plus)
            arr.remove(i)
        }
        bank(ctx, spent)
    }
}
