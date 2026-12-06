package com.wakemeif

import org.json.JSONArray
import org.json.JSONObject

/** One alarm rule: which apps, which keywords/contacts, when, and what kind of alarm. */
data class Rule(
    var id: Long = System.currentTimeMillis(),
    var name: String = "",
    var enabled: Boolean = true,
    var packages: MutableSet<String> = mutableSetOf(),
    var keywords: String = "",
    var contacts: String = "",
    /** Optional: messages containing any of these never ring, even if they match. Empty = off. */
    var excludeKeywords: String = "",
    /** true: keyword AND contact are both required; false: either is enough */
    var requireBoth: Boolean = false,
    var windowEnabled: Boolean = false,
    var windowStart: String = "02:00",
    var windowEnd: String = "13:00",
    /** bit0 = Monday ... bit6 = Sunday */
    var days: Int = ALL_DAYS,
    var minutes: Int = 5,
    var volume: Int = 100,
    var vibrate: Boolean = true,
    var ramp: Boolean = false,
    var snoozeMin: Int = 5,
    /** null = the phone's default alarm sound */
    var soundUri: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("packages", JSONArray(packages.toList()))
        put("keywords", keywords)
        put("contacts", contacts)
        put("excludeKeywords", excludeKeywords)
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

        fun fromJson(o: JSONObject): Rule {
            val set = mutableSetOf<String>()
            o.optJSONArray("packages")?.let { a -> for (i in 0 until a.length()) set += a.getString(i) }
            return Rule(
                id = o.optLong("id", System.currentTimeMillis()),
                name = o.optString("name", ""),
                enabled = o.optBoolean("enabled", true),
                packages = set,
                keywords = o.optString("keywords", ""),
                contacts = o.optString("contacts", ""),
                excludeKeywords = o.optString("excludeKeywords", ""),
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
