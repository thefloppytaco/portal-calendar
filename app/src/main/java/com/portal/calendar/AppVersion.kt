package com.portal.calendar

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Which version this is, and which one was released last on GitHub. */
object AppVersion {
    private const val LATEST = "https://api.github.com/repos/thefloppytaco/portal-calendar/releases/latest"
    private const val OFFICIAL_ID = "com.portal.calendar"
    private val FRESH_MS = TimeUnit.HOURS.toMillis(12)
    private val RETRY_MS = TimeUnit.MINUTES.toMillis(1)

    private class Release(val version: String, val published: String, val url: String)

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
    @Volatile private var latest: Release? = null
    private var checkedAt = 0L
    private var triedAt = 0L

    private fun installed(ctx: Context) = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    private fun version(ctx: Context) = installed(ctx).versionName.orEmpty()

    /** Background-thread only. Asks GitHub at most twice a day, and keeps the last answer if that fails. */
    @Synchronized
    fun refresh() {
        val now = System.currentTimeMillis()
        if (now - checkedAt < FRESH_MS || now - triedAt < RETRY_MS) return
        triedAt = now
        runCatching {
            client.newCall(Request.Builder().url(LATEST).build()).execute().use { r ->
                if (!r.isSuccessful) return
                val o = JSONObject(r.body?.string() ?: return)
                latest = Release(o.getString("tag_name").removePrefix("v"), o.getString("published_at"), o.getString("html_url"))
                checkedAt = now
            }
        }
    }

    fun statusJson(ctx: Context): String {
        val mine = version(ctx)
        return JSONObject().put("version", mine).put("installedAt", installed(ctx).lastUpdateTime)
            .put("official", ctx.packageName == OFFICIAL_ID)
            .apply {
                latest?.let {
                    put("latest", it.version).put("published", it.published).put("url", it.url)
                    put("compared", compare(mine, it.version))
                }
            }.toString()
    }

    /** One line for the board, such as "Version 3.5 · 3.6 is out". */
    fun line(ctx: Context): String {
        val mine = version(ctx)
        val newest = latest?.version ?: return "Version $mine"
        return "Version $mine · " + when {
            compare(mine, newest) < 0 -> "$newest is out"
            compare(mine, newest) == 0 -> "the latest release"
            else -> "latest release $newest"
        }
    }

    /** Below 0 if [a] is older than [b]: "3.9" is older than "3.10", and "3.6" is the same as "3.6.0". */
    fun compare(a: String, b: String): Int {
        val x = numbers(a)
        val y = numbers(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /** The numbers a version starts with; "3.6-test" is 3.6. */
    private fun numbers(version: String): List<Int> =
        Regex("^v?(\\d+(?:\\.\\d+)*)").find(version)?.groupValues?.get(1)?.split(".")?.map { it.toIntOrNull() ?: 0 }.orEmpty()
}
