package com.portal.calendar

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONObject

/**
 * Optional alarm that sounds when a timed event starts, or a chore or routine is due, and
 * keeps going until someone stops it or [EventAlarmSettings.maxMinutes] pass. Off by
 * default, and per Portal (see FamilySync.LOCAL_PREFS).
 *
 * Only the next ring is armed; each sync, ring and change to the family data re-arms it. The system alarm
 * starts [EventAlarmService], which plays the sound and shows [EventAlarmActivity].
 *
 * The board syncs only while it's open and the Portal is awake, so [EventAlarmReceiver] syncs too.
 */
object EventAlarm {
    const val EXTRA_AT = "at"
    const val EXTRA_DUE = "due"

    private const val PREF_ON = "event_alarm"
    private const val PREF_LAST = "event_alarm_last"
    private const val PREF_SNOOZED = "event_alarm_snoozed"

    private val main = Handler(Looper.getMainLooper())

    /** Events from the latest sync; null until this process has synced once. */
    private var events: List<EventInstance>? = null
    @Volatile private var armed: EventAlarmPlan.Ring? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(PREF_ON, false)

    fun setEnabled(ctx: Context, on: Boolean) {
        if (on == isEnabled(ctx)) return
        // Starting "last rung" at now keeps an event already under way from ringing at once.
        prefs(ctx).edit().putBoolean(PREF_ON, on).remove(PREF_SNOOZED)
            .putLong(PREF_LAST, System.currentTimeMillis()).commit()
        main.post {
            if (!on) EventAlarmService.stop(ctx)
            init(ctx)
            if (on && events == null) syncInBackground(ctx) else arm(ctx)
        }
    }

    /** Starts or stops the background sync to match the setting. Called on every process start. */
    fun init(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val tick = PendingIntent.getBroadcast(ctx, 0,
            Intent(ctx, EventAlarmReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT)
        if (isEnabled(ctx))
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + SYNC_MS, SYNC_MS, tick)
        else am.cancel(tick)
    }

    /** Main thread, after every sync. */
    fun onSynced(ctx: Context, all: List<EventInstance>) {
        events = all
        arm(ctx)
    }

    /** Main thread, when [at] starts ringing. False if it already rang, is long past, or alarms were turned off. */
    fun claim(ctx: Context, at: Long): Boolean {
        val p = prefs(ctx)
        if (!isEnabled(ctx)) return false
        val rings = EventAlarmPlan.stillRings(at, p.getLong(PREF_LAST, 0), System.currentTimeMillis())
        if (rings) {
            p.edit().putLong(PREF_LAST, at).commit()
            AlarmLog.rang(ctx, at, EventAlarmService.ringing)
        }
        // Even if this one stays quiet: its alarm is used up, so the next must be armed.
        if (events == null) syncInBackground(ctx) else arm(ctx)
        return rings
    }

    /** Rings waiting out a snooze: a set of "time|what", so it survives the app being killed. */
    private fun snoozes(ctx: Context, now: Long): List<EventAlarmPlan.Item> =
        prefs(ctx).getStringSet(PREF_SNOOZED, null).orEmpty().map {
            EventAlarmPlan.Item(it.substringBefore('|').toLong(), EventAlarmPlan.Due.decode(it.substringAfter('|')))
        }.filter { it.at > now - EventAlarmPlan.GRACE_MS }

    /** Main thread. Silences the alarm and brings the same things back in a few minutes. */
    fun snooze(ctx: Context) {
        val now = System.currentTimeMillis()
        val due = EventAlarmService.due
        if (due.isEmpty()) return
        val wait = EventAlarmSettings.load(ctx).snoozeMinutes * 60_000L
        val at = now + wait
        // A snoozed timer simply counts down again, as event alarms may be off.
        val (timers, others) = due.partition { it.kind == EventAlarmPlan.Kind.TIMER }
        timers.forEach { Timers.start(ctx, it.title, wait) }
        val all = snoozes(ctx, now) + others.map { EventAlarmPlan.Item(at, it) }
        prefs(ctx).edit().putStringSet(PREF_SNOOZED, all.map { "${it.at}|${it.due.encoded}" }.toSet()).commit()
        EventAlarmService.stop(ctx, "snooze")
        arm(ctx)
    }

    /** Main thread. Re-reads the settings, chores and routines, and arms whatever is next. */
    fun arm(ctx: Context) {
        val now = System.currentTimeMillis()
        val next = if (!isEnabled(ctx)) null else {
            val items = EventAlarmSources(ctx, EventAlarmSettings.load(ctx), now).items(events ?: return)
            val all = items + EventAlarmPlan.snoozed(snoozes(ctx, now), items)
            val last = prefs(ctx).getLong(PREF_LAST, 0)
            AlarmLog.plan(ctx, all, EventAlarmPlan.after(last, now), now)
            EventAlarmPlan.next(all, last, now)
        }
        if (!isEnabled(ctx)) AlarmLog.plan(ctx, emptyList(), now, now)
        armed = next
        val am = ctx.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getForegroundService(ctx, 1,
            Intent(ctx, EventAlarmService::class.java)
                .putExtra(EXTRA_AT, next?.at ?: 0L)
                .putExtra(EXTRA_DUE, next?.due.orEmpty().map { it.encoded }.toTypedArray()),
            PendingIntent.FLAG_UPDATE_CURRENT)
        if (next == null) am.cancel(ring)
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, ring)
    }

    /** Syncs without a board on screen; [onSynced] then arms the alarm. */
    fun syncInBackground(ctx: Context, done: () -> Unit = {}) {
        val lock = ctx.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "portalcal:alarmSync")
        lock.acquire(60_000)
        App.instance.sync.requestSync { _, _ ->
            if (lock.isHeld) lock.release()
            done()
        }
    }

    /**
     * Android 10 stops an app opening its Stop screen over another app without "display over
     * other apps". Android 9 has no such rule. The alarm sounds either way.
     */
    private fun needsPermission(ctx: Context) =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(ctx)

    /** Opens that permission on the Portal; works while the calendar is on screen. */
    fun openPermission(ctx: Context) {
        if (App.instance.activeBoard == null)
            throw IllegalArgumentException("open the calendar on the Portal first, then try again")
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun statusJson(ctx: Context): String {
        val o = JSONObject().put("enabled", isEnabled(ctx)).put("ringing", EventAlarmService.ringing)
            .put("needsPermission", needsPermission(ctx))
            .put("settings", EventAlarmSettings.load(ctx).json(ctx))
        armed?.let { o.put("nextAt", it.at).put("nextTitle", it.due.joinToString(", ") { d -> d.title }) }
        return o.toString()
    }

    private const val SYNC_MS = AlarmManager.INTERVAL_FIFTEEN_MINUTES
}

/** Background sync: every 15 minutes, and after a reboot or app update (see [BootReceiver]). */
class EventAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = run(this, context)

    companion object {
        fun run(receiver: BroadcastReceiver, ctx: Context) {
            // Even with a board open: its own sync timer stops while the Portal sleeps.
            if (!EventAlarm.isEnabled(ctx)) return
            val pending = receiver.goAsync()
            val main = Handler(Looper.getMainLooper())
            var finished = false
            val finish = Runnable { if (!finished) { finished = true; pending.finish() } }
            main.postDelayed(finish, 8_000) // a slow feed must not hold the broadcast open
            EventAlarm.syncInBackground(ctx.applicationContext) { finish.run() }
        }
    }
}
