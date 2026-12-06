package com.wakemeif

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.format.DateFormat
import java.util.Date

/**
 * Plays the alarm (sound on the alarm stream + vibration + full-screen notification)
 * and schedules delayed alarms (snooze, test) through [AlarmManager].
 */
object AlarmPlayer {
    private const val CHANNEL = "alarm_v1"
    private const val CHANNEL_SNOOZE = "snooze_v1"
    private const val NOTIF_ID = 4242
    private const val SNOOZE_NOTIF_ID = 4243
    private const val REQ_SCHEDULED = 5

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var prevVolume = -1
    private val handler = Handler(Looper.getMainLooper())
    private var stopTask: Runnable? = null
    private var rampTask: Runnable? = null

    var title: String = ""
        private set
    var reason: String = ""
        private set
    var openIntent: PendingIntent? = null
        private set
    var currentRule: Rule? = null
        private set
    var onStop: (() -> Unit)? = null

    val isPlaying: Boolean get() = player != null

    private val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun start(ctx: Context, rule: Rule, title: String, reason: String, open: PendingIntent?) {
        val app = ctx.applicationContext
        cancelScheduled(app)
        this.title = title
        this.reason = reason
        this.currentRule = rule
        if (open != null) openIntent = open
        if (player != null) { // already ringing: just update the text
            showNotification(app)
            return
        }

        val am = app.getSystemService(AudioManager::class.java)
        try {
            prevVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = (max * rule.volume.coerceIn(10, 100) / 100).coerceAtLeast(1)
            am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (_: Exception) {
            prevVolume = -1
        }

        val mp = createPlayer(app, rule)
        player = mp

        if (rule.ramp) { // fade the volume in over ~30 seconds
            var v = 0.1f
            try { mp.setVolume(v, v) } catch (_: Exception) {}
            val task = object : Runnable {
                override fun run() {
                    v = (v + 0.1f).coerceAtMost(1f)
                    try { player?.setVolume(v, v) } catch (_: Exception) {}
                    if (v < 1f && player != null) handler.postDelayed(this, 3000)
                }
            }
            rampTask = task
            handler.postDelayed(task, 3000)
        }

        if (rule.vibrate) {
            vibrator = if (Build.VERSION.SDK_INT >= 31) {
                app.getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION") app.getSystemService(Vibrator::class.java)
            }
            @Suppress("DEPRECATION")
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 900, 500), 0), alarmAttrs)
        }

        showNotification(app)

        val task = Runnable { stop(app) }
        stopTask = task
        handler.postDelayed(task, rule.minutes.coerceIn(1, 60) * 60_000L)
    }

    private fun createPlayer(app: Context, rule: Rule): MediaPlayer {
        val candidates: List<Uri?> = listOf(
            rule.soundUri?.let { runCatching { Uri.parse(it) }.getOrNull() },
            RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_ALARM),
            Settings.System.DEFAULT_ALARM_ALERT_URI,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            Settings.System.DEFAULT_NOTIFICATION_URI,
        )
        for (uri in candidates.filterNotNull()) {
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(alarmAttrs)
                mp.setDataSource(app, uri)
                mp.isLooping = true
                mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
                mp.prepare()
                mp.start()
                return mp
            } catch (_: Exception) {
                mp.release()
            }
        }
        return MediaPlayer() // no playable sound: vibration and the alarm screen still work
    }

    private fun stopPlayback(app: Context) {
        stopTask?.let { handler.removeCallbacks(it) }
        rampTask?.let { handler.removeCallbacks(it) }
        stopTask = null
        rampTask = null
        player?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        if (prevVolume >= 0) {
            try {
                app.getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, prevVolume, 0)
            } catch (_: Exception) {}
            prevVolume = -1
        }
        app.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }

    /** Stops the alarm completely, including a pending snooze. */
    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        cancelScheduled(app)
        stopPlayback(app)
        onStop?.invoke()
    }

    /** Silences the alarm and rings again after the rule's snooze minutes. */
    fun snooze(ctx: Context) {
        val app = ctx.applicationContext
        val rule = currentRule ?: return stop(app)
        val t = title
        val r = reason
        val o = openIntent
        stopPlayback(app)
        onStop?.invoke()
        val delay = rule.snoozeMin.coerceIn(1, 60) * 60_000L
        schedule(app, rule, t, r, o, delay)
        showSnoozeNotice(app, System.currentTimeMillis() + delay, r)
    }

    /**
     * Rings [rule]'s alarm after [delayMs], even if the app process is killed in the meantime
     * or the phone is dozing. Used for snooze and for the "Test" button.
     *
     * Uses [AlarmManager.setAlarmClock] (exact, Doze-proof, shown as the next alarm in the system clock);
     * falls back to an inexact alarm if the exact-alarm permission was revoked.
     */
    fun schedule(ctx: Context, rule: Rule, title: String, reason: String, open: PendingIntent?, delayMs: Long) {
        val app = ctx.applicationContext
        val intent = scheduledIntent(app)
            .putExtra(AlarmReceiver.EXTRA_RULE, rule.toJson().toString())
            .putExtra(AlarmReceiver.EXTRA_TITLE, title)
            .putExtra(AlarmReceiver.EXTRA_REASON, reason)
            .putExtra(AlarmReceiver.EXTRA_OPEN, open)
        val fire = PendingIntent.getBroadcast(
            app, REQ_SCHEDULED, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = System.currentTimeMillis() + delayMs
        val am = app.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        } else {
            val show = PendingIntent.getActivity(
                app, 0, Intent(app, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fire)
        }
    }

    /** Cancels a pending snooze/test alarm and its notice. */
    fun cancelScheduled(ctx: Context) {
        val app = ctx.applicationContext
        val pending = PendingIntent.getBroadcast(
            app, REQ_SCHEDULED, scheduledIntent(app),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            app.getSystemService(AlarmManager::class.java).cancel(pending)
            pending.cancel()
        }
        app.getSystemService(NotificationManager::class.java).cancel(SNOOZE_NOTIF_ID)
    }

    private fun scheduledIntent(app: Context) =
        Intent(app, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE)

    private fun showSnoozeNotice(app: Context, at: Long, reason: String) {
        val res = Appearance.wrap(app)
        val time = DateFormat.getTimeFormat(res).format(Date(at))
        val nm = app.getSystemService(NotificationManager::class.java)
        // Re-registered every time so the channel name follows language changes.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SNOOZE, res.getString(R.string.channel_snooze), NotificationManager.IMPORTANCE_LOW)
        )
        val cancel = PendingIntent.getBroadcast(
            app, 3, Intent(app, StopReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(app, CHANNEL_SNOOZE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(res.getString(R.string.snoozed_title, time))
            .setContentText(reason.replace('\n', ' '))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null as Icon?, res.getString(R.string.notif_cancel), cancel).build())
            .build()
        try { nm.notify(SNOOZE_NOTIF_ID, n) } catch (_: SecurityException) {}
    }

    private fun showNotification(app: Context) {
        val res = Appearance.wrap(app)
        val nm = app.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, res.getString(R.string.channel_alarm), NotificationManager.IMPORTANCE_HIGH).apply {
                description = res.getString(R.string.channel_alarm_desc)
                setSound(null, null) // MediaPlayer plays the sound
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }
        val full = PendingIntent.getActivity(
            app, 1,
            Intent(app, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getBroadcast(
            app, 2, Intent(app, StopReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snooze = PendingIntent.getBroadcast(
            app, 4, Intent(app, StopReceiver::class.java).setAction(StopReceiver.ACTION_SNOOZE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = Notification.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("⏰ $title")
            .setContentText(reason.replace('\n', ' '))
            .setStyle(Notification.BigTextStyle().bigText(reason))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null as Icon?, res.getString(R.string.stop), stop).build())
        val sm = currentRule?.snoozeMin ?: 0
        if (sm > 0) b.addAction(Notification.Action.Builder(null as Icon?, res.getString(R.string.notif_snooze, sm), snooze).build())
        try {
            nm.notify(NOTIF_ID, b.build())
        } catch (_: SecurityException) {
            // Without notification permission the alarm still rings; it can be stopped from the app.
        }
    }
}
