package com.wakemeif

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** All data stays on the phone, in the app's private storage. */
class Store(ctx: Context) {
    private val app = ctx.applicationContext
    private val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var masterEnabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    // ---- quick pause (Quick Settings tile) ----
    /** Alarms are silenced until this time (epoch millis); 0 = not paused. */
    var pausedUntil: Long
        get() = sp.getLong("pausedUntil", 0L)
        set(v) = sp.edit().putLong("pausedUntil", v).apply()

    /** How long the tile pauses alarms for. */
    var pauseMinutes: Int
        get() = sp.getInt("pauseMinutes", 60)
        set(v) = sp.edit().putInt("pauseMinutes", v).apply()

    fun isPaused(now: Long = System.currentTimeMillis()) = pausedUntil > now

    // ---- appearance (Settings) ----
    /** "" = the phone's language, otherwise "en" / "tr" */
    var language: String
        get() = sp.getString(KEY_LANGUAGE, "") ?: ""
        set(v) = sp.edit().putString(KEY_LANGUAGE, v).apply()

    /** [Appearance.THEME_SYSTEM] / [Appearance.THEME_LIGHT] / [Appearance.THEME_DARK] */
    var theme: Int
        get() = sp.getInt(KEY_THEME, Appearance.THEME_SYSTEM)
        set(v) = sp.edit().putInt(KEY_THEME, v).apply()

    /** Lets open screens notice a language or theme change and recreate themselves. */
    val appearanceStamp: String get() = "$language|$theme"

    // ---- rules ----
    fun rules(): MutableList<Rule> {
        val raw = sp.getString("rules", null) ?: return createDefaults()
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

    /** On first launch, creates two example rules (WhatsApp + Gmail) in the chosen language. */
    private fun createDefaults(): MutableList<Rule> {
        val res = Appearance.wrap(app, language, theme)
        val wa = Rule(
            id = 1,
            name = res.getString(R.string.default_rule_messages),
            packages = mutableSetOf(WA, WAB),
            keywords = res.getString(R.string.default_keywords),
        )
        val gm = wa.copy(id = 2, name = res.getString(R.string.default_rule_mail), packages = mutableSetOf(GMAIL))
        val l = mutableListOf(wa, gm)
        saveRules(l)
        return l
    }

    // ---- backup ----
    /** Serializes the rules for export. */
    fun exportJson(): String = backupJson(rules())

    /** Replaces the current rules with the ones from a backup file. */
    fun replaceRules(list: List<Rule>) = saveRules(list)

    // ---- never ring twice for the same message ----
    fun markFired(fingerprint: String): Boolean {
        val list = (sp.getString("fired", "") ?: "").split('\n').filter { it.isNotEmpty() }.toMutableList()
        if (fingerprint in list) return false
        list.add(fingerprint)
        while (list.size > 500) list.removeAt(0)
        sp.edit().putString("fired", list.joinToString("\n")).apply()
        return true
    }

    // ---- last notification seen per app (watched apps only) ----
    fun setSeen(pkg: String) = sp.edit().putLong("seen_$pkg", System.currentTimeMillis()).apply()
    fun seen(pkg: String): Long = sp.getLong("seen_$pkg", 0L)

    // ---- alarm history ----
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
        const val PREFS = "wakemeif"
        const val KEY_LANGUAGE = "language"
        const val KEY_THEME = "theme"
        private const val BACKUP_FORMAT = "wakemeif-rules"

        fun backupJson(rules: List<Rule>): String = JSONObject()
            .put("format", BACKUP_FORMAT)
            .put("version", 1)
            .put("rules", JSONArray().apply { rules.forEach { put(it.toJson()) } })
            .toString(2)

        /** Reads a backup file; returns null if it is not a WakeMeIf backup. Rule ids are regenerated to avoid clashes. */
        fun parseBackup(text: String): List<Rule>? = try {
            val o = JSONObject(text)
            if (o.optString("format") != BACKUP_FORMAT) {
                null
            } else {
                val a = o.getJSONArray("rules")
                val base = System.currentTimeMillis()
                List(a.length()) { Rule.fromJson(a.getJSONObject(it)).apply { id = base + it } }
            }
        } catch (_: Exception) {
            null
        }

        const val WA = "com.whatsapp"
        const val WAB = "com.whatsapp.w4b"
        const val GMAIL = "com.google.android.gm"

        /** Well-known apps shown first in the picker (the name is a fallback if the app is not installed) */
        val PRESETS = linkedMapOf(
            WA to "WhatsApp",
            WAB to "WhatsApp Business",
            GMAIL to "Gmail",
            "com.microsoft.office.outlook" to "Outlook",
            "com.samsung.android.email.provider" to "Samsung Email",
            "com.samsung.android.messaging" to "Samsung Messages (SMS)",
            "com.google.android.apps.messaging" to "Google Messages (SMS)",
            "org.telegram.messenger" to "Telegram",
            "com.linkedin.android" to "LinkedIn",
        )

        fun appLabel(ctx: Context, pkg: String): String = try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            PRESETS[pkg] ?: pkg
        }
    }
}
