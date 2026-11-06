package com.uyandir.alarm

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bildirim dinleyici. (Sınıf adı ilk sürümden kaldı; değiştirilirse bildirim erişimi yeniden istenir.)
 * Sadece en az bir kuralda seçili olan uygulamaların bildirimlerine bakar, diğerlerini hemen bırakır.
 */
class WaListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val store = Store(this)
        val pkg = sbn.packageName
        val rules = store.rules().filter { it.enabled && pkg in it.packages }
        if (rules.isEmpty()) return
        store.setSeen(pkg)
        if (!store.masterEnabled) return

        val n = sbn.notification
        val skipFlags = Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or
            Notification.FLAG_FOREGROUND_SERVICE
        if ((n.flags and skipFlags) != 0) return

        val msgs = extract(sbn)
        if (msgs.isEmpty()) return

        for (r in rules) {
            if (!Matcher.inWindow(r)) continue
            val reason = Matcher.findNew(msgs, r, store, sbn.key) ?: continue
            val app = Store.appLabel(this, pkg)
            val time = SimpleDateFormat("dd.MM HH:mm", Locale("tr", "TR")).format(Date())
            store.addLog("$time • ${r.name} • $app\n${reason.replace("\n", " — ")}")
            AlarmPlayer.start(this, r, "${r.name} ($app)", reason, n.contentIntent)
            break
        }
    }

    override fun onListenerDisconnected() {
        requestRebind(ComponentName(this, WaListenerService::class.java))
    }

    @Suppress("DEPRECATION")
    private fun extract(sbn: StatusBarNotification): List<Matcher.Msg> {
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val conv = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty()
        val chat = conv.ifEmpty { title }
        val out = mutableListOf<Matcher.Msg>()

        // Mesajlaşma uygulamaları (WhatsApp, Telegram, SMS) MessagingStyle kullanır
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

        // Mail ve diğer uygulamalar: başlık = gönderen, metin = konu + önizleme
        if (out.isEmpty()) {
            val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            if (text.isNotBlank() || title.isNotBlank()) {
                out += Matcher.Msg(title, listOf(text, sub).filter { it.isNotBlank() }.joinToString("\n"), 0L, chat)
            }
            // Birden çok mail tek bildirimde (InboxStyle): her satır "Gönderen  Konu"
            ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
                val s = line.toString()
                if (s.isNotBlank()) out += Matcher.Msg(s, s, 0L, title)
            }
        }
        return out
    }
}
