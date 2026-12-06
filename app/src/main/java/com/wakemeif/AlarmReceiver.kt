package com.wakemeif

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONObject

/**
 * Fired by [android.app.AlarmManager] when a snoozed or test alarm is due.
 * Everything needed to ring is carried in the intent, so it works even after the process was killed.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val rule = try {
            Rule.fromJson(JSONObject(intent.getStringExtra(EXTRA_RULE) ?: return))
        } catch (_: Exception) {
            return
        }
        @Suppress("DEPRECATION")
        val open = intent.getParcelableExtra<PendingIntent>(EXTRA_OPEN)
        AlarmPlayer.start(
            context,
            rule,
            intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            intent.getStringExtra(EXTRA_REASON).orEmpty(),
            open,
        )
    }

    companion object {
        const val ACTION_FIRE = "com.wakemeif.FIRE"
        const val EXTRA_RULE = "rule"
        const val EXTRA_TITLE = "title"
        const val EXTRA_REASON = "reason"
        const val EXTRA_OPEN = "open"
    }
}
