package com.uyandir.alarm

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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AlarmPlayer {
    private const val CHANNEL = "alarm_v1"
    private const val CHANNEL_SNOOZE = "snooze_v1"
    private const val NOTIF_ID = 4242
    private const val SNOOZE_NOTIF_ID = 4243

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var prevVolume = -1
    private val handler = Handler(Looper.getMainLooper())
    private var stopTask: Runnable? = null
    private var rampTask: Runnable? = null
    private var delayedTask: Runnable? = null
    private var delayedLock: PowerManager.WakeLock? = null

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
        cancelDelayed(app)
        this.title = title
        this.reason = reason
        this.currentRule = rule
        if (open != null) openIntent = open
        if (player != null) { // zaten Ã§alÄ±yor: sadece metni gÃ¼ncelle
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

        if (rule.ramp) { // sesi 30 sn iÃ§inde yavaÅŸ yavaÅŸ aÃ§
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
        return MediaPlayer() // ses Ã§alÄ±namasa da titreÅŸim + ekran Ã§alÄ±ÅŸsÄ±n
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

    /** AlarmÄ± tamamen durdurur (bekleyen ertelemeyi de iptal eder). */
    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        cancelDelayed(app)
        stopPlayback(app)
        onStop?.invoke()
    }

    /** AlarmÄ± susturur, kuraldaki dakika kadar sonra tekrar Ã§alar. */
    fun snooze(ctx: Context) {
        val app = ctx.applicationContext
        val rule = currentRule ?: return stop(app)
        val t = title
        val r = reason
        val o = openIntent
        stopPlayback(app)
        onStop?.invoke()
        val mins = rule.snoozeMin.coerceIn(1, 60)
        runLater(app, mins * 60_000L) { start(app, rule, t, r, o) }

        val at = SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date(System.currentTimeMillis() + mins * 60_000L))
        val nm = app.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_SNOOZE) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_SNOOZE, "Ertelenen alarm", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val cancel = PendingIntent.getBroadcast(
            app, 3, Intent(app, StopReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(app, CHANNEL_SNOOZE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("ğŸ’¤ Ertelendi: $at'de tekrar Ã§alacak")
            .setContentText(r.replace('\n', ' '))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null as Icon?, "Ä°PTAL ET", cancel).build())
            .build()
        try { nm.notify(SNOOZE_NOTIF_ID, n) } catch (_: SecurityException) {}
    }

    /** Test iÃ§in: ekran kilitliyken de zamanÄ±nda Ã§alsÄ±n diye kÄ±sa sÃ¼reli uyanÄ±k tutma kilidi ile. */
    fun runLater(ctx: Context, delayMs: Long, block: () -> Unit) {
        val app = ctx.applicationContext
        cancelDelayed(app)
        val lock = app.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "uyandir:delay")
        lock.acquire(delayMs + 15_000L)
        delayedLock = lock
        val task = Runnable {
            delayedTask = null
            releaseLock()
            app.getSystemService(NotificationManager::class.java).cancel(SNOOZE_NOTIF_ID)
            block()
        }
        delayedTask = task
        handler.postDelayed(task, delayMs)
    }

    private fun cancelDelayed(app: Context) {
        delayedTask?.let { handler.removeCallbacks(it) }
        delayedTask = null
        releaseLock()
        app.getSystemService(NotificationManager::class.java).cancel(SNOOZE_NOTIF_ID)
    }

    private fun releaseLock() {
        delayedLock?.let { if (it.isHeld) it.release() }
        delayedLock = null
    }

    private fun showNotification(app: Context) {
        val nm = app.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Ã–nemli mesaj alarmÄ±"
                setSound(null, null) // sesi MediaPlayer Ã§alÄ±yor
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
            .setContentTitle("â° $title")
            .setContentText(reason.replace('\n', ' '))
            .setStyle(Notification.BigTextStyle().bigText(reason))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null as Icon?, "DURDUR", stop).build())
        val sm = currentRule?.snoozeMin ?: 0
        if (sm > 0) b.addAction(Notification.Action.Builder(null as Icon?, "$sm DK ERTELE", snooze).build())
        try {
            nm.notify(NOTIF_ID, b.build())
        } catch (_: SecurityException) {
            // bildirim izni yoksa alarm yine de Ã§alar; uygulamadan durdurulur
        }
    }
}
