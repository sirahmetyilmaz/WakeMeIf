package com.uyandir.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_SNOOZE) AlarmPlayer.snooze(context) else AlarmPlayer.stop(context)
    }

    companion object {
        const val ACTION_SNOOZE = "com.uyandir.alarm.SNOOZE"
    }
}
