package com.uyandir.alarm

import android.content.Context
import org.json.JSONArray

/** Tüm veriler sadece telefonda, uygulamanın kendi alanında tutulur. */
class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("uyandir", Context.MODE_PRIVATE)

    var masterEnabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    // ---- kurallar ----
    fun rules(): MutableList<Rule> {
        val raw = sp.getString("rules", null) ?: return migrate()
        return try {
            val a = JSONArray(raw)
            MutableList(a.length()) { Rule.fromJson(a.getJSONObject(it)) }
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveRules(list: List<Rule>) {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        sp.edit().putString("rules", a.toString()).apply()
    }

    fun rule(id: Long): Rule? = rules().firstOrNull { it.id == id }

    fun upsert(r: Rule) {
        val l = rules()
        val i = l.indexOfFirst { it.id == r.id }
        if (i >= 0) l[i] = r else l.add(r)
        saveRules(l)
    }

    fun delete(id: Long) = saveRules(rules().filter { it.id != id })

    /** İlk sürümün tek ayarını iki kurala çevirir (WhatsApp + Gmail). */
    private fun migrate(): MutableList<Rule> {
        val wa = Rule(
            id = 1,
            name = "İş mesajları (WhatsApp)",
            packages = mutableSetOf(WA, WAB),
            keywords = sp.getString("keywords", null) ?: DEFAULT_KEYWORDS,
            contacts = sp.getString("contacts", "") ?: "",
            windowEnabled = sp.getBoolean("windowEnabled", false),
            windowStart = sp.getString("windowStart", "02:00") ?: "02:00",
            windowEnd = sp.getString("windowEnd", "13:00") ?: "13:00",
            minutes = sp.getInt("alarmMinutes", 5),
        )
        val gm = wa.copy(id = 2, name = "İş mailleri (Gmail)", packages = mutableSetOf(GMAIL))
        val l = mutableListOf(wa, gm)
        saveRules(l)
        return l
    }

    // ---- aynı mesaj için tekrar çalmasın ----
    fun markFired(fingerprint: String): Boolean {
        val list = (sp.getString("fired", "") ?: "").split('\n').filter { it.isNotEmpty() }.toMutableList()
        if (fingerprint in list) return false
        list.add(fingerprint)
        while (list.size > 500) list.removeAt(0)
        sp.edit().putString("fired", list.joinToString("\n")).apply()
        return true
    }

    // ---- uygulama başına son görülen bildirim (sadece dinlenen uygulamalar) ----
    fun setSeen(pkg: String) = sp.edit().putLong("seen_$pkg", System.currentTimeMillis()).apply()
    fun seen(pkg: String): Long = sp.getLong("seen_$pkg", 0L)

    // ---- alarm geçmişi ----
    fun addLog(line: String) {
        val l = logs().toMutableList()
        l.add(0, line)
        while (l.size > 50) l.removeAt(l.size - 1)
        sp.edit().putString("log", JSONArray(l).toString()).apply()
    }

    fun logs(): List<String> = try {
        val a = JSONArray(sp.getString("log", "[]"))
        List(a.length()) { a.getString(it) }
    } catch (_: Exception) {
        emptyList()
    }

    fun clearLog() = sp.edit().remove("log").apply()

    companion object {
        const val WA = "com.whatsapp"
        const val WAB = "com.whatsapp.w4b"
        const val GMAIL = "com.google.android.gm"

        /** Seçim listesinde en üstte gösterilen bilinen uygulamalar */
        val PRESETS = linkedMapOf(
            WA to "WhatsApp",
            WAB to "WhatsApp Business",
            GMAIL to "Gmail",
            "com.microsoft.office.outlook" to "Outlook",
            "com.samsung.android.email.provider" to "Samsung E-posta",
            "com.samsung.android.messaging" to "Samsung Mesajlar (SMS)",
            "com.google.android.apps.messaging" to "Google Mesajlar (SMS)",
            "org.telegram.messenger" to "Telegram",
            "com.linkedin.android" to "LinkedIn",
        )

        const val DEFAULT_KEYWORDS =
            "görüşme, mülakat, mulakat, başvuru, interview, pozisyon, özgeçmiş, cv, " +
                "insan kaynakları, ik departmanı, işe alım, teams, zoom, google meet, meet.google, " +
                "online görüşme, uzaktan görüşme, iş teklifi"

        fun appLabel(ctx: Context, pkg: String): String = try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            PRESETS[pkg] ?: pkg
        }
    }
}
