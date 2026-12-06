package com.wakemeif

import android.app.Activity
import android.content.Context
import android.os.Bundle

/** Base for all screens: applies the language and theme from Settings and recreates the screen when they change. */
abstract class BaseActivity : Activity() {
    private var stamp = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Appearance.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        stamp = Store(this).appearanceStamp
    }

    override fun onResume() {
        super.onResume()
        // If language/theme changed in Settings, redraw this screen when returning to it
        if (Store(this).appearanceStamp != stamp) recreate()
    }
}
