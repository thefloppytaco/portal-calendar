package com.portal.calendar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Loops the event alarm until [stop] or the time limit. It plays the sound itself on the alarm stream
 * because a notification's own sound was silent on the Android 10 Portal this was
 * tested on.
 */
class EventAlarmService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null
    private var lock: PowerManager.WakeLock? = null
    private var lastStartId = 0

    /**
     * Names the last start seen, so Android refuses if another alarm is on its way in: stopping
     * then would crash the app. Tries again in case that one turns out not to ring.
     */
    private val timeUp = object : Runnable {
        override fun run() {
            if (!stopSelfResult(lastStartId)) handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val stop = intent?.getStringExtra(EXTRA_STOP)
        if (stop != null) {
            silence(stop)
            startForeground(NOTIFICATION_ID, notification())
            stopSelf(startId) // stays up if another alarm is already on its way in
            return START_NOT_STICKY
        }
        val at = intent?.getLongExtra(EventAlarm.EXTRA_AT, 0) ?: 0
        val new = intent?.getStringArrayExtra(EventAlarm.EXTRA_DUE).orEmpty().map(EventAlarmPlan.Due::decode)
        val redelivered = flags and START_FLAG_REDELIVERY != 0 // killed mid-ring: carry on
        val test = intent?.getBooleanExtra(EXTRA_TEST, false) == true
        val isTimer = intent?.getBooleanExtra(Timers.EXTRA_TIMERS, false) == true
        val finished = if (isTimer) Timers.claim(this) else emptyList()
        val ours = if (isTimer) finished.isNotEmpty() || redelivered
            else test || EventAlarm.claim(this, at) || (redelivered && EventAlarm.isEnabled(this))
        if (ours) {
            due = (due + finished.ifEmpty { new }).distinct()
            ring()
        }
        // Required within seconds of startForegroundService, even if there's nothing to ring.
        startForeground(NOTIFICATION_ID, notification())
        if (!ringing) stopSelf(startId)
        listener?.invoke() // an open Stop screen adds the new event
        return if (ringing) START_REDELIVER_INTENT else START_NOT_STICKY
    }

    private fun ring() {
        if (!ringing) {
            ringing = true
            lock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "portalcal:eventAlarm")
                .apply { acquire() }
            track = runCatching { alarmTrack().apply { play() } }.getOrNull()
        }
        // The screensaver draws above activities, and Immortal reopens its photo frame when
        // it's dismissed, so put the Stop screen back on top (same approach as App's takeover).
        App.instance.wake("portalcal:eventAlarm")
        handler.removeCallbacksAndMessages(null)
        // Counted from the latest thing to ring, so a new one always gets its full time.
        val limit = EventAlarmSettings.load(this).maxMinutes
        if (limit > 0) handler.postDelayed(timeUp, limit * 60_000L)
        for (delay in longArrayOf(300, 1500, 3500, 7000))
            handler.postDelayed({ EventAlarmActivity.showIfRinging(this) }, delay)
    }

    override fun onDestroy() {
        silence("limit") // Stop and Snooze have silenced it by now
        super.onDestroy()
    }

    private fun silence(how: String) {
        if (ringing) AlarmLog.ended(this, how)
        handler.removeCallbacksAndMessages(null)
        track?.run { runCatching { stop() }; release() }
        track = null
        lock?.release()
        lock = null
        ringing = false
        due = emptyList()
        listener?.invoke()
    }

    /** Only what a foreground service requires: the Portal has no banners to show it in. */
    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Event alarm", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(due.joinToString(", ") { it.title }.ifEmpty { "Event alarm" })
            .setContentIntent(PendingIntent.getActivity(this, 2,
                EventAlarmActivity.intent(this), PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
    }

    /** Three beeps and a pause, looped by the audio system until stopped. */
    private fun alarmTrack(): AudioTrack {
        val rate = 44_100
        val pcm = ShortArray(rate * 2)
        for (beep in 0 until 3) {
            val from = beep * rate * 3 / 10
            val len = rate / 5
            for (i in 0 until len) {
                val fade = min(1.0, min(i, len - i) / (rate * 0.01)) // no clicks at the edges
                pcm[from + i] = (sin(2 * PI * 880 * i / rate) * fade * 0.8 * Short.MAX_VALUE)
                    .toInt().toShort()
            }
        }
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder()
                .setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        t.write(pcm, 0, pcm.size)
        t.setLoopPoints(0, pcm.size, -1)
        return t
    }

    companion object {
        private const val CHANNEL = "event_alarm"
        private const val NOTIFICATION_ID = 2
        private const val EXTRA_TEST = "test"
        private const val EXTRA_STOP = "stop"

        @Volatile var ringing = false
            private set
        /** What is being announced; main thread only. */
        var due: List<EventAlarmPlan.Due> = emptyList()
            private set
        /** The Stop screen, told when the ring starts, gains an event, or ends. */
        var listener: (() -> Unit)? = null

        fun test(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, EventAlarmService::class.java)
                .putExtra(EXTRA_TEST, true)
                .putExtra(EventAlarm.EXTRA_DUE,
                    arrayOf(EventAlarmPlan.Due(EventAlarmPlan.Kind.TEST, "Test alarm", 0).encoded)))
        }

        /** Queued behind any start: stopService right after one makes Android crash the app. */
        fun stop(ctx: Context, how: String = "stop") {
            ctx.startForegroundService(Intent(ctx, EventAlarmService::class.java).putExtra(EXTRA_STOP, how))
        }
    }
}
