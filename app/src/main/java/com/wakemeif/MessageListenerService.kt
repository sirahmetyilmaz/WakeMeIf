package com.wakemeif

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.Date

/**
 * Notification listener. Note: renaming this class makes Android ask the user for notification access again.
 * Only looks at notifications from apps used by at least one rule; everything else is dropped immediately.
 */
class MessageListenerService : NotificationListenerService() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(Appearance.wrap(base)) // alarm texts in the chosen language
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val store = Store(this)
        val pkg = sbn.packageName
        val rules = store.rules().filter { it.enabled && pkg in it.packages }
        if (rules.isEmpty()) return
        store.setSeen(pkg)
        if (!store.masterEnabled || store.isPaused()) return

        val n = sbn.notification
        val skipFlags = Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or
            Notification.FLAG_FOREGROUND_SERVICE
        if ((n.flags and skipFlags) != 0) return

        val msgs = extract(sbn)
        if (msgs.isEmpty()) return

        for (r in rules) {
            if (!Matcher.inWindow(r)) continue
            val hit = Matcher.findNew(msgs, r, sbn.key, markFired = store::markFired) ?: continue
            val why = listOfNotNull(
                hit.contact?.let { getString(R.string.reason_contact, it) },
                hit.keyword?.let { getString(R.string.reason_keyword, it) },
            ).joinToString(" + ")
            val reason = "$why\n${hit.sender}: ${hit.text.take(200)}"
            val app = Store.appLabel(this, pkg)
            val time = shortDateTimeFormat(this).format(Date())
            store.addLog("$time • ${r.name} • $app\n${reason.replace("\n", " — ")}")
            AlarmPlayer.start(this, r, "${r.name} ($app)", reason, n.contentIntent)
            break
        }
    }

    override fun onListenerDisconnected() {
        requestRebind(ComponentName(this, MessageListenerService::class.java))
    }

    @Suppress("DEPRECATION")
    private fun extract(sbn: StatusBarNotification): List<Matcher.Msg> {
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val conv = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty()
        val chat = conv.ifEmpty { title }
        val out = mutableListOf<Matcher.Msg>()

        // Messaging apps (WhatsApp, Telegram, SMS) use MessagingStyle
        val arr = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (arr != null) {
            for (p in arr) {
                val b = p as? Bundle ?: continue
                val text = b.getCharSequence("text")?.toString() ?: continue
                val person = b.getParcelable<Person>("sender_person")
                val sender = person?.name?.toString()
                    ?: b.getCharSequence("sender")?.toString()
                    ?: chat
                out += Matcher.Msg(sender, text, b.getLong("time"), chat)
            }
        }

        // Email and other apps: title = sender, text = subject + preview
        if (out.isEmpty()) {
            val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            if (text.isNotBlank() || title.isNotBlank()) {
                out += Matcher.Msg(title, listOf(text, sub).filter { it.isNotBlank() }.joinToString("\n"), 0L, chat)
            }
            // Several emails in one notification (InboxStyle): each line is "Sender  Subject"
            ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
                val s = line.toString()
                if (s.isNotBlank()) out += Matcher.Msg(s, s, 0L, title)
            }
        }
        return out
    }
}
