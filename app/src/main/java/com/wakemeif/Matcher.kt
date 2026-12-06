package com.wakemeif

import java.util.Calendar
import java.util.Locale

/**
 * Pure Kotlin matching logic. It has no Android dependencies, so it runs in plain JVM unit tests.
 */
object Matcher {
    private val TR = Locale.forLanguageTag("tr-TR")
    private val PARENS = Regex("\\(.*?\\)")
    private const val STALE_MS = 30 * 60_000L

    /** sender: who wrote it, chat: conversation/group name, time: 0 if unknown */
    data class Msg(val sender: String, val text: String, val time: Long, val chat: String)

    /** Ignores case and Turkish accents: "GÖRÜŞME" == "gorusme". Turkish casing keeps I/ı/İ/i right. */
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
        val cleanWho = who.replace(PARENS, " ") // "Ahmet (3 messages)" -> "Ahmet"
        val ed = digits(entry)
        if (ed.length >= 7) {
            val wd = digits(cleanWho)
            // 0532..., +90 532..., 90532... are the same number: compare the last 10 digits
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
        val dayIdx = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Monday = 0
        if ((r.days and (1 shl dayIdx)) == 0) return false
        if (!r.windowEnabled) return true
        val s = parseTime(r.windowStart) ?: return true
        val e = parseTime(r.windowEnd) ?: return true
        if (s == e) return true
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return if (s < e) m in s until e else (m >= s || m < e) // window crossing midnight
    }

    /** A matching message and why it matched. Turning this into text is the UI's job (for i18n). */
    data class Hit(val contact: String?, val keyword: String?, val sender: String, val text: String)

    /**
     * Returns the newest message that matches the rule and has not rung before, or null.
     * Marks every matching message as "fired" for this rule.
     *
     * @param markFired records a fingerprint; returns false if it was already recorded (usually [Store.markFired]).
     */
    fun findNew(
        msgs: List<Msg>,
        r: Rule,
        notifKey: String,
        now: Long = System.currentTimeMillis(),
        markFired: (String) -> Boolean,
    ): Hit? {
        val keywords = splitList(r.keywords).map(::norm).filter { it.isNotEmpty() }
        val contacts = splitList(r.contacts)
        val excluded = splitList(r.excludeKeywords).map(::norm).filter { it.isNotEmpty() }
        if (keywords.isEmpty() && contacts.isEmpty()) return null
        var result: Hit? = null

        for (m in msgs.asReversed()) { // newest first
            if (m.time > 0 && now - m.time > STALE_MS) continue

            val normText = norm(m.text + " " + m.chat)
            if (excluded.any { normText.contains(it) }) continue

            val who = listOf(m.sender, m.chat).filter { it.isNotBlank() }
            val contact = contacts.firstOrNull { c -> who.any { contactMatches(c, it) } }
            val keyword = keywords.firstOrNull { normText.contains(it) }

            val hit = if (r.requireBoth) {
                (contacts.isEmpty() || contact != null) && (keywords.isEmpty() || keyword != null)
            } else {
                contact != null || keyword != null
            }
            if (!hit) continue

            val fp = "${r.id}|$notifKey|${m.sender}|${m.text}|${m.time}".hashCode().toString()
            if (!markFired(fp)) continue

            if (result == null) result = Hit(contact, keyword, m.sender, m.text)
        }
        return result
    }
}
