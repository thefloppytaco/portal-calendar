package com.portal.calendar

import android.content.Context
import fi.iki.elonen.NanoHTTPD

/**
 * Tiny HTTP server so calendars are configured from a phone instead of by
 * typing on the Portal. GET / serves the setup page; the page talks JSON to
 * /api/config and /api/sync.
 */
class ConfigServer(
    private val ctx: Context,
    private val store: ConfigStore,
    port: Int = PORT,
    private val onConfigChanged: () -> Unit
) : NanoHTTPD(port) {

    private class BodyTooLarge : Exception("request body too large")

    override fun serve(session: IHTTPSession): Response = try {
        gate(session) ?: route(session)
    } catch (e: BodyTooLarge) {
        // The unread body is still on the socket — don't let keep-alive reuse it.
        newFixedLengthResponse(Response.Status.PAYLOAD_TOO_LARGE, "application/json",
            "{\"error\":\"request too large\"}").apply { addHeader("connection", "close") }
    } catch (e: IllegalArgumentException) {
        newFixedLengthResponse(Response.Status.BAD_REQUEST, "application/json",
            "{\"error\":${jsonStr(e.message ?: "invalid input")}}")
    } catch (e: java.net.UnknownHostException) {
        newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, "application/json",
            "{\"error\":\"The Portal can't reach the internet\"}")
    } catch (e: org.json.JSONException) {
        newFixedLengthResponse(Response.Status.BAD_REQUEST, "application/json",
            "{\"error\":${jsonStr("something is missing or wrong in that request: ${e.message}")}}")
    } catch (e: Exception) {
        newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "application/json",
            "{\"error\":${jsonStr(e.message ?: e.javaClass.simpleName)}}")
    }

    /** The caller's pairing token: a phone sends a cookie, a spoke Portal a header. */
    private fun token(s: IHTTPSession): String? =
        s.headers[Pairing.HEADER] ?: s.cookies.read(Pairing.COOKIE)

    /** Handles pairing itself, and turns away unpaired callers when pairing is on. */
    private fun gate(s: IHTTPSession): Response? {
        if (s.uri == "/pair") return pair(s)
        if (Pairing.allows(s.uri, Pairing.required(ctx), Pairing.isPaired(ctx, token(s)))) return null
        if (s.uri == "/" || s.uri == "/index.html")
            return newFixedLengthResponse(Response.Status.OK, "text/html", pairPage(""))
        // The unread body is still on the socket, so don't let keep-alive reuse it.
        return newFixedLengthResponse(Response.Status.UNAUTHORIZED, "application/json",
            "{\"error\":\"This phone isn't paired. Open Settings on the Portal and scan the code.\"}")
            .apply { addHeader("connection", "close") }
    }

    /** GET is the scanned QR or the typed-in code; POST is a spoke Portal. */
    private fun pair(s: IHTTPSession): Response {
        if (s.method == Method.POST) {
            val o = org.json.JSONObject(readBody(s))
            if (!Pairing.code.accepts(o.optString("code")))
                throw IllegalArgumentException("that code is wrong or has expired")
            return json(org.json.JSONObject()
                .put("token", Pairing.add(ctx, o.optString("name", "Portal"))).toString())
        }
        val code = s.parameters["code"]?.firstOrNull().orEmpty()
        // The board's QR is also how a paired phone opens the page: don't list it twice.
        val paired = Pairing.isPaired(ctx, token(s))
        if (!paired && (code.isEmpty() || !Pairing.code.accepts(code)))
            return newFixedLengthResponse(Response.Status.OK, "text/html",
                pairPage(if (code.isEmpty()) "" else "That code is wrong or has expired."))
        return newFixedLengthResponse(Response.Status.REDIRECT, "text/html", "").apply {
            addHeader("Location", "/")
            addHeader("Cache-Control", "no-store") // it's a 301; a cached one would skip the cookie
            if (!paired) setPairedCookie(s, this)
        }
    }

    /** Turns the lock on without locking out the phone that asked for it. */
    private fun lockFor(s: IHTTPSession, r: Response): Response {
        Pairing.setRequired(ctx, true)
        if (!Pairing.isPaired(ctx, token(s))) setPairedCookie(s, r)
        onConfigChanged() // the board may be showing the plain setup QR
        return r
    }

    private fun setPairedCookie(s: IHTTPSession, r: Response) {
        val t = Pairing.add(ctx, Pairing.deviceName(s.headers["user-agent"]))
        r.addHeader("Set-Cookie",
            "${Pairing.COOKIE}=$t; Path=/; Max-Age=34560000; HttpOnly; SameSite=Lax")
    }

    private fun pairPage(error: String) =
        ctx.assets.open("pair.html").bufferedReader().readText().replace("{{error}}", error)

    private fun route(s: IHTTPSession): Response = when {
        s.uri == "/" || s.uri == "/index.html" -> {
            val html = ctx.assets.open("config.html").bufferedReader().readText()
            newFixedLengthResponse(Response.Status.OK, "text/html", html)
        }
        s.uri in PAGE_FILES -> newFixedLengthResponse(Response.Status.OK, PAGE_FILES[s.uri],
            ctx.assets.open(s.uri.drop(1)).bufferedReader().readText()).apply { addHeader("Cache-Control", "no-cache") }
        s.uri == "/api/secure" && s.method == Method.GET ->
            json("{\"port\":${App.instance.securePort}}")
        s.uri == "/api/config" && s.method == Method.GET ->
            json(store.feedsJson())
        s.uri == "/api/config" && s.method == Method.POST -> {
            store.saveJson(readBody(s))
            onConfigChanged()
            json("{\"ok\":true}")
        }
        s.uri == "/api/sync" && s.method == Method.POST -> {
            readBody(s) // drain — an unread body corrupts the next keep-alive request
            val now = System.currentTimeMillis()
            if (store.feeds().isEmpty()) throw IllegalArgumentException("add a calendar first, under More, Calendars")
            onConfigChanged()
            if (App.instance.activeBoard == null) EventAlarm.syncInBackground(ctx)
            json("{\"from\":$now}")
        }
        // Finished once "at" has reached the "from" that starting it gave.
        s.uri == "/api/sync" && s.method == Method.GET ->
            json(org.json.JSONObject().put("at", App.instance.sync.lastStarted)
                .put("problems", org.json.JSONArray(App.instance.sync.lastProblems)).toString())
        s.uri == "/manifest.json" && s.method == Method.GET ->
            newFixedLengthResponse(Response.Status.OK, "application/json", """
                {"name":"Family Calendar","short_name":"Family",
                 "start_url":"/","display":"standalone",
                 "background_color":"#f4f1ea","theme_color":"#f0584c",
                 "icons":[{"src":"/icon.svg","sizes":"any","type":"image/svg+xml"}]}
            """.trimIndent())
        s.uri == "/icon.svg" && s.method == Method.GET ->
            newFixedLengthResponse(Response.Status.OK, "image/svg+xml",
                "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\">" +
                "<rect width=\"100\" height=\"100\" rx=\"24\" fill=\"#F0584C\"/>" +
                "<rect x=\"16\" y=\"28\" width=\"68\" height=\"56\" rx=\"10\" fill=\"white\"/>" +
                "<rect x=\"24\" y=\"42\" width=\"32\" height=\"9\" rx=\"4.5\" fill=\"#2BB3A3\"/>" +
                "<rect x=\"24\" y=\"56\" width=\"44\" height=\"9\" rx=\"4.5\" fill=\"#F2A93B\"/>" +
                "<rect x=\"24\" y=\"70\" width=\"24\" height=\"9\" rx=\"4.5\" fill=\"#4FA3E3\"/></svg>")
        s.uri == "/api/members" && s.method == Method.GET ->
            json(Members.publicJson(ctx)) // PINs never go over HTTP
        s.uri == "/api/members" && s.method == Method.POST -> {
            Members.save(ctx, readBody(s))
            json(Members.publicJson(ctx))
        }
        s.uri == "/api/birthdays" && s.method == Method.GET ->
            json(Birthdays.json(ctx))
        s.uri == "/api/birthdays" && s.method == Method.POST -> {
            val out = Birthdays.mutate(ctx, org.json.JSONObject(readBody(s)))
            onConfigChanged() // puts it on the calendar
            json(out)
        }
        s.uri == "/api/alarmlog" && s.method == Method.GET ->
            json(AlarmLog.json(ctx))
        s.uri == "/api/history" && s.method == Method.GET ->
            json(TaskHistory.json(ctx))
        s.uri == "/api/aisles" && s.method == Method.GET ->
            json(Aisles.json(ctx))
        s.uri == "/api/aisles" && s.method == Method.POST ->
            json(Aisles.mutate(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/aisles/map" && s.method == Method.GET -> Aisles.map(ctx, s.parameters["shop"]?.firstOrNull().orEmpty())?.let {
            newFixedLengthResponse(Response.Status.OK, "image/jpeg", it.inputStream(), it.length())
                .apply { addHeader("Cache-Control", "no-store") }
        } ?: throw IllegalArgumentException("no store map yet")
        s.uri == "/api/aisles/map" && s.method == Method.POST ->
            org.json.JSONObject(readBody(s)).let { json(Aisles.setMap(ctx, it.getString("shopId"), it.optString("image"))) }
        s.uri == "/api/aisles/read" && s.method == Method.POST ->
            json(Aisles.readMap(ctx, org.json.JSONObject(readBody(s)).getString("shopId")))
        s.uri == "/api/lists" && s.method == Method.GET ->
            json(FamilyLists.json(ctx))
        s.uri == "/api/lists" && s.method == Method.POST ->
            json(FamilyLists.mutate(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/gtasks/link" && s.method == Method.POST -> {
            GoogleTasks.link(ctx, org.json.JSONObject(readBody(s)).getString("listId"))
            json(FamilyLists.json(ctx))
        }
        s.uri == "/api/gtasks/unlink" && s.method == Method.POST -> {
            GoogleTasks.unlink(ctx, org.json.JSONObject(readBody(s)).getString("listId"))
            json(FamilyLists.json(ctx))
        }
        s.uri == "/api/chores" && s.method == Method.GET ->
            json(Chores.statusJson(ctx))
        s.uri == "/api/chores" && s.method == Method.POST ->
            json(Chores.mutate(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/rewards" && s.method == Method.GET ->
            json(Rewards.statusJson(ctx))
        s.uri == "/api/rewards" && s.method == Method.POST ->
            json(Rewards.mutate(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/timers" && s.method == Method.GET ->
            json(Timers.statusJson(ctx))
        s.uri == "/api/timers" && s.method == Method.POST ->
            json(Timers.mutate(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/routines" && s.method == Method.GET ->
            json(Routines.statusJson(ctx))
        s.uri == "/api/routines" && s.method == Method.POST ->
            json(Routines.mutate(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/meals" && s.method == Method.GET ->
            json(Meals.statusJson(ctx))
        s.uri == "/api/meals" && s.method == Method.POST ->
            json(Meals.mutate(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/ai" && s.method == Method.GET ->
            json(Gemini.statusJson(ctx))
        s.uri == "/api/ai" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            json(Gemini.setConfig(ctx,
                if (o.has("enabled")) o.getBoolean("enabled") else null,
                if (o.has("key")) o.getString("key") else null,
                if (o.has("model")) o.getString("model") else null))
        }
        s.uri == "/api/ai/import" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            json(Gemini.smartImport(ctx,
                o.optString("text").takeIf { it.isNotEmpty() },
                o.optString("image").takeIf { it.isNotEmpty() },
                o.optString("mime").takeIf { it.isNotEmpty() }))
        }
        s.uri == "/api/ai/voice" && s.method == Method.POST -> // only what was heard: nothing is added
            json(Gemini.voiceCommand(ctx, org.json.JSONObject(readBody(s)).getString("audio")).toString())
        s.uri == "/api/ai/apply" && s.method == Method.POST ->
            json(Gemini.applyProposals(ctx, org.json.JSONObject(readBody(s))))
        s.uri == "/api/ai/recipe" && s.method == Method.POST ->
            json(Gemini.recipe(ctx, org.json.JSONObject(readBody(s)).getString("dish")))
        s.uri == "/api/ai/meal" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            json(Gemini.planMeal(ctx,
                o.getString("dish"), o.getString("date"), o.getString("slot"),
                o.optBoolean("groceries", true)))
        }
        s.uri == "/api/setup" && s.method == Method.GET ->
            json("{\"fresh\":${store.feeds().isEmpty() && !store.wizardDone()}}")
        s.uri == "/api/setup" && s.method == Method.POST -> {
            readBody(s) // drain — an unread body corrupts the next keep-alive request
            store.setWizardDone()
            json("{\"fresh\":false}")
        }
        s.uri == "/api/features" && s.method == Method.GET ->
            json(featuresJson())
        s.uri == "/api/features" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            for (key in listOf("chores", "lists", "meals", "routines"))
                if (o.has(key)) store.setFeature(key, o.getBoolean(key))
            App.instance.notifyDataChanged()
            json(featuresJson())
        }
        s.uri == "/api/pairing" && s.method == Method.GET ->
            json(Pairing.statusJson(ctx, token(s)))
        s.uri == "/api/pairing" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            o.optString("remove").takeIf { it.isNotEmpty() }?.let { Pairing.remove(ctx, it) }
            val ok = json("{\"ok\":true}")
            if (o.optBoolean("required")) lockFor(s, ok)
            else {
                if (o.has("required")) {
                    Pairing.setRequired(ctx, o.getBoolean("required"))
                    onConfigChanged()
                }
                ok
            }
        }
        s.uri == "/api/pin" && s.method == Method.GET ->
            json("{\"enabled\":${store.pin().isNotEmpty()}}")
        s.uri == "/api/pin" && s.method == Method.POST -> {
            store.setPin(org.json.JSONObject(readBody(s)).optString("pin"))
            json("{\"enabled\":${store.pin().isNotEmpty()}}")
        }
        s.uri == "/api/version" && s.method == Method.GET -> {
            AppVersion.refresh()
            json(AppVersion.statusJson(ctx))
        }
        s.uri == "/api/weather" && s.method == Method.GET ->
            json(Weather.statusJson(ctx))
        s.uri == "/api/weather/search" && s.method == Method.POST ->
            json(Weather.search(org.json.JSONObject(readBody(s)).getString("q")).toString())
        s.uri == "/api/weather/set" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            Weather.set(ctx,
                if (o.has("lat")) o.getDouble("lat") else null,
                if (o.has("lon")) o.getDouble("lon") else null,
                if (o.has("label")) o.getString("label") else null,
                if (o.has("unit")) o.getString("unit") else null)
            Weather.maybeRefresh(ctx, force = true) // worker thread; fine
            json(Weather.statusJson(ctx))
        }
        s.uri == "/api/weather/clear" && s.method == Method.POST -> {
            readBody(s) // drain
            Weather.clear(ctx)
            App.instance.notifyDataChanged()
            json(Weather.statusJson(ctx))
        }
        s.uri == "/api/writers" && s.method == Method.GET ->
            json(Writers.statusJson(ctx))
        s.uri == "/api/target" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            Writers.setTarget(ctx, o.getString("kind"), o.getString("id"))
            json(Writers.statusJson(ctx))
        }
        s.uri == "/api/icloud/connect" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            // "server" is optional: blank/absent = iCloud, otherwise a CalDAV server address.
            val server = if (o.isNull("server")) "" else o.getString("server").trim()
            CalDav.connect(ctx, server, o.getString("email").trim(), o.getString("password").trim())
            Writers.ensureDefault(ctx)
            json(Writers.statusJson(ctx))
        }
        s.uri == "/api/icloud/disconnect" && s.method == Method.POST -> {
            readBody(s) // drain
            CalDav.disconnect(ctx)
            Writers.ensureDefault(ctx)
            json(Writers.statusJson(ctx))
        }
        s.uri == "/api/google/begin" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            val url = if (o.optBoolean("drive")) GoogleCal.beginDrive(ctx)
                else GoogleCal.begin(ctx, o.getString("clientId").trim(), o.getString("clientSecret").trim())
            json(org.json.JSONObject().put("authUrl", url).toString())
        }
        s.uri == "/api/google/code" && s.method == Method.POST -> {
            GoogleCal.finish(ctx, org.json.JSONObject(readBody(s)).getString("code"))
            Writers.ensureDefault(ctx)
            json(Writers.statusJson(ctx))
        }
        s.uri == "/api/google/disconnect" && s.method == Method.POST -> {
            readBody(s) // drain
            GoogleCal.disconnect(ctx)
            Writers.ensureDefault(ctx)
            json(Writers.statusJson(ctx))
        }
        // Landing spot if the user swaps localhost→portal-ip on the Google
        // redirect URL: completes the connection right here.
        s.uri == "/oauth" && s.method == Method.GET -> {
            val code = s.parameters["code"]?.firstOrNull()
            val msg = try {
                if (code.isNullOrEmpty()) throw IllegalArgumentException("no code in the URL")
                GoogleCal.finish(ctx, code)
                Writers.ensureDefault(ctx)
                "✓ Google Calendar connected — you can close this tab and go back to the setup page."
            } catch (e: Exception) {
                "Couldn't finish the Google sign-in: ${e.message}"
            }
            newFixedLengthResponse(Response.Status.OK, "text/html",
                "<html><body style=\"font-family:sans-serif;background:#f4f1ea;color:#333a45;padding:40px;\"><h2>$msg</h2></body></html>")
        }
        s.uri == "/api/events" && s.method == Method.GET -> {
            val from = s.parameters["from"]?.firstOrNull()
            if (from == null) json(EventEdits.upcomingJson(ctx)) else json(EventEdits.upcomingJson(ctx,
                runCatching { java.time.LocalDate.parse(from) }.getOrElse { throw IllegalArgumentException("that isn't a date") },
                (s.parameters["days"]?.firstOrNull()?.toLongOrNull() ?: 1).coerceIn(1, 42)))
        }
        s.uri == "/api/event/delete" && s.method == Method.POST -> {
            val uid = org.json.JSONObject(readBody(s)).getString("uid")
            if (!Writers.deleteEvent(ctx, uid))
                throw IllegalArgumentException("this event isn't on a calendar connected for two-way sync")
            DeletedEvents.suppress(ctx, uid)
            App.instance.lastEvents = App.instance.lastEvents.filterNot { it.uid == uid }
            onConfigChanged()
            json(EventEdits.upcomingJson(ctx))
        }
        s.uri == "/api/event" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            val title = o.getString("title").trim()
            if (title.isEmpty()) throw IllegalArgumentException("the event needs a title")
            val allDay = o.optBoolean("allDay", false)
            // optString turns a JSON null into the string "null" — normalize.
            val time = o.optString("time").takeIf { it.isNotEmpty() && it != "null" }
            val (start, end) = CalDav.eventWindow(
                o.getString("date"), time,
                o.optInt("durationMins", 60), allDay)
            if (o.has("uid")) {
                val ev = EventEdits.find(o.getString("uid"), o.getLong("was"), o.getString("feed"))
                // The form has no end date, so an all-day event keeps its number of days.
                if (ev.recurring) EventEdits.save(ctx, ev, title, IcsText.Timing(ev.start, ev.end, ev.allDay))
                else EventEdits.save(ctx, ev, title, IcsText.Timing(start,
                    if (allDay && ev.allDay) CalDav.addDays(start, CalDav.daysBetween(ev.start, ev.end)) else end, allDay))
            } else Writers.addEvent(ctx, title, start, end, allDay, IcsText.Repeat.of(o.optString("repeat")))
            onConfigChanged() // pull feeds so the new event shows up ASAP
            json("{\"ok\":true}")
        }
        s.uri == "/api/validate" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            val count = App.instance.sync.validateFeed(
                o.getString("url"), ConfigStore.cleanSource(if (o.isNull("source")) null else o.optString("source")))
            json("{\"ok\":true,\"events\":$count}")
        }
        s.uri == "/api/export" && s.method == Method.GET ->
            newFixedLengthResponse(Response.Status.OK, "text/plain", ConfigBundle.export(ctx))
        s.uri == "/api/import" && s.method == Method.POST -> {
            ConfigBundle.import(ctx, readBody(s))
            App.instance.notifyDataChanged() // refresh chores/lists/meals tabs
            onConfigChanged() // rebuilds the board (layout/feeds/creds all may differ)
            App.instance.onMain { EventAlarm.init(ctx) } // the backup may have the alarm on
            json("{\"ok\":true}")
        }
        s.uri == "/api/backup" && s.method == Method.GET ->
            json(Backup.statusJson(ctx))
        s.uri == "/api/backup" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            if (o.has("password")) Backup.setPassword(ctx, o.getString("password"))
            if (o.has("every")) Backup.setEvery(ctx, o.getString("every"))
            if (o.optBoolean("now")) Backup.run(ctx)
            json(Backup.statusJson(ctx))
        }
        s.uri == "/api/backup/copies" && s.method == Method.GET ->
            json(Backup.copiesJson(ctx))
        s.uri == "/api/backup/file" && s.method == Method.GET ->
            newFixedLengthResponse(Response.Status.OK, "application/octet-stream", Backup.sealed(ctx)).apply {
                addHeader("Content-Disposition", "attachment; filename=\"${Backup.fileName()}\"")
            }
        s.uri == "/api/backup/restore" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            if (o.optBoolean("undo")) Backup.undo(ctx)
            else Backup.restore(ctx, o.optString("id").ifEmpty { null },
                o.optString("file").ifEmpty { null }, o.optString("password"))
            FamilySync.applyRole(ctx) // the restored setup may be a hub's
            App.instance.notifyDataChanged()
            onConfigChanged()
            json(Backup.statusJson(ctx))
        }
        s.uri == "/api/layout" && s.method == Method.GET ->
            json(org.json.JSONObject()
                .put("weekStart", store.weekStart())
                .put("weekStartResolved", store.weekStartResolved())
                .put("defaultView", store.defaultView())
                .put("home", store.home())
                .put("orientation", store.orientation())
                .put("orientationSwap", store.orientationSwap())
                .put("theme", store.theme()).toString())
        s.uri == "/api/layout" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            if (o.has("weekStart")) store.setWeekStart(o.getInt("weekStart"))
            if (o.has("defaultView")) store.setDefaultView(o.getInt("defaultView"))
            if (o.has("home")) store.setHome(o.getString("home"))
            if (o.has("orientation")) store.setOrientation(o.getString("orientation"))
            if (o.has("orientationSwap")) store.setOrientationSwap(o.getBoolean("orientationSwap"))
            if (o.has("theme")) store.setTheme(o.getString("theme"))
            onConfigChanged() // re-render / rebuild (week start, theme, orientation)
            json(org.json.JSONObject()
                .put("weekStart", store.weekStart())
                .put("defaultView", store.defaultView())
                .put("home", store.home())
                .put("orientation", store.orientation())
                .put("orientationSwap", store.orientationSwap())
                .put("theme", store.theme()).toString())
        }
        s.uri == "/api/scale" && s.method == Method.GET ->
            json("{\"scale\":${store.uiScale()}}")
        s.uri == "/api/scale" && s.method == Method.POST -> {
            store.setUiScale(org.json.JSONObject(readBody(s)).getDouble("scale").toFloat())
            onConfigChanged() // board notices the change and rebuilds itself
            json("{\"scale\":${store.uiScale()}}")
        }
        // Live zoom while the page's slider is being dragged — GPU transform
        // only; the drag-end POST to /api/scale does the real re-layout.
        s.uri == "/api/scale/preview" && s.method == Method.POST -> {
            val v = org.json.JSONObject(readBody(s)).getDouble("scale").toFloat()
            App.instance.onMain { App.instance.activeBoard?.previewScale(v) }
            json("{\"ok\":true}")
        }
        // ---- Hub-and-spoke family sync ----
        s.uri == "/api/familysync" && s.method == Method.GET ->
            json(FamilySync.statusJson(ctx))
        s.uri == "/api/familysync" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            val hubCode = o.optString("hubCode")
            if (hubCode.isNotEmpty()) {
                // Not via setConfig: that restarts discovery and forgets the hub we found.
                FamilySync.pairWithHub(ctx, hubCode)
                // We now hold the hub's data and a key to it, so an open page here would bypass its lock.
                lockFor(s, json(FamilySync.statusJson(ctx)))
            } else {
                FamilySync.setConfig(ctx,
                    if (o.has("role")) o.getString("role") else null,
                    if (o.has("manualHub")) o.getString("manualHub") else null,
                    if (o.has("mirrorAll")) o.getBoolean("mirrorAll") else null)
                json(FamilySync.statusJson(ctx))
            }
        }
        // Served by a hub to its spokes: raw shared family files (no secrets).
        s.uri == "/api/family" && s.method == Method.GET ->
            json(FamilySync.snapshotJson(ctx))
        // Mirror-all: the hub's whole config bundle (includes feeds + credentials).
        s.uri == "/api/family/full" && s.method == Method.GET ->
            newFixedLengthResponse(Response.Status.OK, "text/plain", ConfigBundle.export(ctx))
        s.uri == "/api/effects" && s.method == Method.GET ->
            json("{\"enabled\":${store.choreEffects()}}")
        s.uri == "/api/effects" && s.method == Method.POST -> {
            store.setChoreEffects(org.json.JSONObject(readBody(s)).getBoolean("enabled"))
            json("{\"enabled\":${store.choreEffects()}}")
        }
        s.uri == "/api/eventalarm" && s.method == Method.GET ->
            json(EventAlarm.statusJson(ctx))
        s.uri == "/api/eventalarm" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            if (o.has("enabled")) EventAlarm.setEnabled(ctx, o.getBoolean("enabled"))
            o.optJSONObject("settings")?.let {
                EventAlarmSettings.update(ctx, it)
                App.instance.onMain { EventAlarm.arm(ctx) }
            }
            when (o.optString("action")) {
                "test" -> EventAlarmService.test(ctx)
                "stop" -> EventAlarmService.stop(ctx)
                "snooze" -> {
                    if (!EventAlarmService.ringing) throw IllegalArgumentException("nothing is ringing")
                    App.instance.onMain { EventAlarm.snooze(ctx) }
                }
                "permission" -> EventAlarm.openPermission(ctx)
            }
            json(EventAlarm.statusJson(ctx))
        }
        s.uri == "/api/screensaver" && s.method == Method.GET ->
            json(Screensaver.statusJson(ctx))
        s.uri == "/api/screensaver" && s.method == Method.POST -> {
            val o = org.json.JSONObject(readBody(s))
            if (o.has("mode")) Screensaver.setMode(ctx, o.getString("mode"))
            if (o.has("yieldMinutes")) Screensaver.setYieldMinutes(ctx, o.getInt("yieldMinutes"))
            json(Screensaver.statusJson(ctx))
        }
        else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "not found")
    }

    /**
     * Reads the raw body as UTF-8. NanoHTTPD's parseBody() decodes bodies
     * without an explicit charset as Latin-1, which mangles emoji and any
     * non-ASCII text (chore icons, event titles…).
     */
    private fun readBody(s: IHTTPSession): String {
        val len = s.headers["content-length"]?.toIntOrNull() ?: 0
        // A bogus/hostile Content-Length would otherwise allocate the whole
        // claimed size on a 256MB-heap device → OOM → process death.
        if (len > MAX_BODY) throw BodyTooLarge()
        if (len <= 0) {
            val files = HashMap<String, String>()
            s.parseBody(files)
            return files["postData"] ?: ""
        }
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = s.inputStream.read(buf, read, len - read)
            if (n <= 0) break
            read += n
        }
        return String(buf, 0, read, Charsets.UTF_8)
    }

    // "routines" defaults off (opt-in tab); the rest default on.
    private fun featuresJson(): String = org.json.JSONObject()
        .put("chores", store.featureEnabled("chores"))
        .put("lists", store.featureEnabled("lists"))
        .put("meals", store.featureEnabled("meals"))
        .put("routines", store.featureEnabled("routines", default = false))
        .toString()

    private fun json(body: String) =
        newFixedLengthResponse(Response.Status.OK, "application/json", body)

    // org.json handles control characters too (raw \n in an error message
    // would otherwise produce an unparsable error response).
    private fun jsonStr(s: String): String = org.json.JSONObject.quote(s)

    companion object {
        // portal-remote already owns 8080 on this device.
        const val PORT = 8090
        private val PAGE_FILES = mapOf("/app.css" to "text/css",
            "/app.js" to "text/javascript", "/quick.js" to "text/javascript")

        // Generous for base64 photos on /api/ai/import, tiny vs the heap.
        const val MAX_BODY = 16 * 1024 * 1024
    }
}
