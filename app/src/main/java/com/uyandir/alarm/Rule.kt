package com.uyandir.alarm

import org.json.JSONArray
import org.json.JSONObject

/** Bir alarm kuralı: hangi uygulamada, hangi kelime/kişi, ne zaman, nasıl bir alarm. */
data class Rule(
    var id: Long = System.currentTimeMillis(),
    var name: String = "Yeni kural",
    var enabled: Boolean = true,
    var packages: MutableSet<String> = mutableSetOf(),
    var keywords: String = "",
    var contacts: String = "",
    /** true: kelime VE kişi birlikte; false: biri yeterli */
    var requireBoth: Boolean = false,
    var windowEnabled: Boolean = false,
    var windowStart: String = "02:00",
    var windowEnd: String = "13:00",
    /** bit0 = Pazartesi ... bit6 = Pazar */
    var days: Int = ALL_DAYS,
    var minutes: Int = 5,
    var volume: Int = 100,
    var vibrate: Boolean = true,
    var ramp: Boolean = false,
    var snoozeMin: Int = 5,
    /** null = telefonun varsayılan alarm sesi */
    var soundUri: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("packages", JSONArray(packages.toList()))
        put("keywords", keywords)
        put("contacts", contacts)
        put("requireBoth", requireBoth)
        put("windowEnabled", windowEnabled)
        put("windowStart", windowStart)
        put("windowEnd", windowEnd)
        put("days", days)
        put("minutes", minutes)
        put("volume", volume)
        put("vibrate", vibrate)
        put("ramp", ramp)
        put("snoozeMin", snoozeMin)
        put("soundUri", soundUri ?: JSONObject.NULL)
    }

    companion object {
        const val ALL_DAYS = 0x7F
        val DAY_NAMES = arrayOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

        fun fromJson(o: JSONObject): Rule {
            val set = mutableSetOf<String>()
            o.optJSONArray("packages")?.let { a -> for (i in 0 until a.length()) set += a.getString(i) }
            return Rule(
                id = o.optLong("id", System.currentTimeMillis()),
                name = o.optString("name", "Kural"),
                enabled = o.optBoolean("enabled", true),
                packages = set,
                keywords = o.optString("keywords", ""),
                contacts = o.optString("contacts", ""),
                requireBoth = o.optBoolean("requireBoth", false),
                windowEnabled = o.optBoolean("windowEnabled", false),
                windowStart = o.optString("windowStart", "02:00"),
                windowEnd = o.optString("windowEnd", "13:00"),
                days = o.optInt("days", ALL_DAYS),
                minutes = o.optInt("minutes", 5),
                volume = o.optInt("volume", 100),
                vibrate = o.optBoolean("vibrate", true),
                ramp = o.optBoolean("ramp", false),
                snoozeMin = o.optInt("snoozeMin", 5),
                soundUri = if (o.isNull("soundUri")) null else o.optString("soundUri"),
            )
        }
    }
}
