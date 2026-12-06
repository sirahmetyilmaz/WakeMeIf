package com.wakemeif

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/**
 * Applies the language and theme picked inside the app (without AndroidX).
 * Used in attachBaseContext of activities and services, and wherever text is built in the background (alarm notification).
 */
object Appearance {
    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    /** "" = the phone's language. */
    val LANGUAGES = listOf("", "en", "tr")

    fun wrap(base: Context): Context {
        val sp = base.applicationContext.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
        return wrap(base, sp.getString(Store.KEY_LANGUAGE, "") ?: "", sp.getInt(Store.KEY_THEME, THEME_SYSTEM))
    }

    fun wrap(base: Context, language: String, theme: Int): Context {
        if (language.isEmpty() && theme == THEME_SYSTEM) return base
        val cfg = Configuration(base.resources.configuration)
        if (language.isNotEmpty()) cfg.setLocales(LocaleList(Locale.forLanguageTag(language)))
        if (theme != THEME_SYSTEM) {
            val night = if (theme == THEME_DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        }
        return base.createConfigurationContext(cfg)
    }

    fun locale(ctx: Context): Locale = ctx.resources.configuration.locales[0]
}
