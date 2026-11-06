package com.uyandir.alarm

import java.util.Calendar
import java.util.Locale

object Matcher {
    private val TR = Locale("tr", "TR")
    private val PARENS = Regex("\\(.*?\\)")
    private const val STALE_MS = 30 * 60_000L

    /** sender: gönderen, chat: sohbet/grup adı, time: 0 ise bilinmiyor */
    data class Msg(val sender: String, val text: String, val time: Long, val chat: String)

    /** Türkçe karakter ve büyük/küçük harf farkını yok sayar: "GÖRÜŞME" == "gorusme" */
    fun norm(s: String): String = buildString(s.length) {
        for (c in s.lowercase(TR)) {
            append(
                when (c) {
                    'ı' -> 'i'; 'ş' -> 's'; 'ğ' -> 'g'; 'ü' -> 'u'; 'ö' -> 'o'; 'ç' -> 'c'
                    'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'
                    else -> c
                }
            )
        }
    }

    fun splitList(s: String): List<String> =
        s.split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }

    private fun digits(s: String) = s.filter { it.isDigit() }
    private fun tail(d: String) = if (d.length > 10) d.takeLast(10) else d

    fun contactMatches(entry: String, who: String): Boolean {
        val cleanWho = who.replace(PARENS, " ") // "Ahmet (3 mesaj)" -> "Ahmet"
        val ed = digits(entry)
        if (ed.length >= 7) {
            val wd = digits(cleanWho)
            // 0532..., +90 532..., 90532... hepsi aynı: son 10 haneye bak
            return wd.length >= 7 && tail(wd) == tail(ed)
        }
        val ne = norm(entry)
        return ne.isNotEmpty() && norm(cleanWho).contains(ne)
    }

    fun parseTime(t: String): Int? {
        val parts = t.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].trim().toIntOrNull() ?: return null
        val m = parts[1].trim().toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun inWindow(r: Rule, now: Calendar = Calendar.getInstance()): Boolean {
        val dayIdx = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Pazartesi = 0
        if ((r.days and (1 shl dayIdx)) == 0) return false
        if (!r.windowEnabled) return true
        val s = parseTime(r.windowStart) ?: return true
        val e = parseTime(r.windowEnd) ?: return true
        if (s == e) return true
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return if (s < e) m in s until e else (m >= s || m < e) // gece yarısını geçen aralık
    }

    /**
     * Kurala uyan ve daha önce alarm çalmamış ilk mesajın açıklamasını döner; yoksa null.
     * Eşleşen tüm mesajları bu kural için "çalındı" diye işaretler.
     */
    fun findNew(msgs: List<Msg>, r: Rule, store: Store, notifKey: String): String? {
        val keywords = splitList(r.keywords).map(::norm).filter { it.isNotEmpty() }
        val contacts = splitList(r.contacts)
        if (keywords.isEmpty() && contacts.isEmpty()) return null
        val now = System.currentTimeMillis()
        var reason: String? = null

        for (m in msgs.asReversed()) { // en yeni mesaj önce
            if (m.time > 0 && now - m.time > STALE_MS) continue

            val who = listOf(m.sender, m.chat).filter { it.isNotBlank() }
            val contact = contacts.firstOrNull { c -> who.any { contactMatches(c, it) } }
            val normText = norm(m.text + " " + m.chat)
            val keyword = keywords.firstOrNull { normText.contains(it) }

            val hit = if (r.requireBoth) {
                (contacts.isEmpty() || contact != null) && (keywords.isEmpty() || keyword != null)
            } else {
                contact != null || keyword != null
            }
            if (!hit) continue

            val fp = "${r.id}|$notifKey|${m.sender}|${m.text}|${m.time}".hashCode().toString()
            if (!store.markFired(fp)) continue

            if (reason == null) {
                val why = listOfNotNull(
                    contact?.let { "Kişi: $it" },
                    keyword?.let { "\"$it\" geçti" },
                ).joinToString(" + ")
                reason = "$why\n${m.sender}: ${m.text.take(200)}"
            }
        }
        return reason
    }
}
