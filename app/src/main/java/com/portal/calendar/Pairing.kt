package com.portal.calendar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Optional lock on the setup page: once on, only phones (and Portals) that were
 * paired with the code on the board can use it. A paired phone holds a random
 * token in a cookie; a paired spoke Portal sends the same kind of token in a
 * header. Off by default, so nothing changes for existing installs.
 */
object Pairing {
    const val HEADER = "x-portalhub-token"
    /** Cookies ignore the port, so two builds on one Portal need different names. */
    val COOKIE = "portalhub_${ConfigServer.PORT}"

    private const val REQUIRED = "pair_required"
    private const val DEVICES = "pair_devices"
    private const val MAX_DEVICES = 30

    /** This device's own pairing state: never exported, and kept across an import. */
    val PREFS = setOf(REQUIRED, DEVICES, FamilySync.HUB_TOKEN)

    val code = PairingCode()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun required(ctx: Context): Boolean = prefs(ctx).getBoolean(REQUIRED, false)

    private fun devices(ctx: Context) = JSONArray(prefs(ctx).getString(DEVICES, "[]"))

    private fun save(ctx: Context, list: List<JSONObject>) {
        prefs(ctx).edit().putString(DEVICES, JSONArray(list).toString()).commit()
    }

    private fun list(ctx: Context) = devices(ctx).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    @Synchronized
    fun setRequired(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(REQUIRED, on).commit()
    }

    /** Whether the page or API at [uri] may be served to this caller. */
    fun allows(uri: String, required: Boolean, paired: Boolean): Boolean =
        !required || paired || uri == "/manifest.json" || uri == "/icon.svg"

    fun isPaired(ctx: Context, token: String?): Boolean {
        if (token.isNullOrEmpty() || token.length > 128) return false
        val h = PairingCode.hash(token)
        return list(ctx).any { it.optString("hash") == h }
    }

    /** Remembers a new device and returns its token, which is never stored here. */
    @Synchronized
    fun add(ctx: Context, name: String): String {
        val token = PairingCode.newToken()
        val entry = JSONObject().put("id", UUID.randomUUID().toString())
            .put("name", name.take(40)).put("hash", PairingCode.hash(token))
            .put("at", System.currentTimeMillis())
        save(ctx, (list(ctx) + entry).takeLast(MAX_DEVICES))
        return token
    }

    @Synchronized
    fun remove(ctx: Context, id: String) = save(ctx, list(ctx).filter { it.optString("id") != id })

    fun statusJson(ctx: Context, token: String?): String {
        val mine = token?.let { PairingCode.hash(it) }
        val out = JSONArray()
        list(ctx).forEach {
            out.put(JSONObject().put("id", it.optString("id")).put("name", it.optString("name"))
                .put("at", it.optLong("at")).put("me", it.optString("hash") == mine))
        }
        return JSONObject().put("required", required(ctx)).put("devices", out).toString()
    }

    /** "iPhone", "Android phone"… so the list of paired devices makes sense. */
    fun deviceName(userAgent: String?): String {
        val ua = userAgent.orEmpty()
        return when {
            "iPhone" in ua -> "iPhone"
            "iPad" in ua -> "iPad"
            "Android" in ua -> if ("Mobile" in ua) "Android phone" else "Android tablet"
            "Macintosh" in ua -> "Mac"
            "Windows" in ua -> "Windows PC"
            else -> "Browser"
        }
    }
}
