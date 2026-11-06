package com.uyandir.alarm

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.app.ActivityOptions
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmActivity : Activity() {
    private lateinit var titleView: TextView
    private lateinit var reasonView: TextView
    private lateinit var clockView: TextView
    private lateinit var snoozeBtn: Button
    private var pulse: ObjectAnimator? = null
    private val finisher: () -> Unit = { runOnUiThread { finish() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val ui = Ui(this, LinearLayout(this))
        fun px(v: Int) = ui.px(v)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(24), px(40), px(24), px(32))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFB91C1C.toInt(), 0xFFDC2626.toInt(), 0xFFEA580C.toInt()),
            )
            fitsSystemWindows = true
        }

        clockView = TextView(this).apply {
            textSize = 56f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL))
            gravity = Gravity.CENTER
        }
        root.addView(clockView)

        // nabız gibi atan zil
        val ring = FrameLayout(this)
        val halo = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x33FFFFFF) }
        }
        ring.addView(halo, FrameLayout.LayoutParams(px(170), px(170), Gravity.CENTER))
        val icon = ImageView(this).apply { setImageDrawable(getDrawable(R.mipmap.ic_launcher)) }
        ring.addView(icon, FrameLayout.LayoutParams(px(120), px(120), Gravity.CENTER))
        root.addView(ring, LinearLayout.LayoutParams(px(190), px(190)).apply { topMargin = px(24) })
        pulse = ObjectAnimator.ofPropertyValuesHolder(
            halo,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.85f, 1.1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.85f, 1.1f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.4f),
        ).apply {
            duration = 800
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }

        titleView = TextView(this).apply {
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        root.addView(titleView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(20) })

        reasonView = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(0xF0FFFFFF.toInt())
            setLineSpacing(0f, 1.2f)
            setPadding(px(16), px(14), px(16), px(14))
            background = ui.rounded(0x26000000, 18)
            maxLines = 6
        }
        root.addView(reasonView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(16) })

        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f)) // boşluk

        fun bigButton(text: String, filled: Boolean, onClick: () -> Unit) = Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = if (filled) 22f else 17f
            setTypeface(typeface, Typeface.BOLD)
            stateListAnimator = null
            setTextColor(if (filled) 0xFFB91C1C.toInt() else Color.WHITE)
            background = if (filled) ui.ripple(ui.rounded(Color.WHITE, 40), 40)
            else ui.ripple(ui.rounded(0x33FFFFFF, 40), 40, 0x33FFFFFF)
            setOnClickListener { onClick() }
        }
        root.addView(bigButton("DURDUR", true) { AlarmPlayer.stop(this) },
            LinearLayout.LayoutParams(-1, px(72)))
        snoozeBtn = bigButton("", false) { AlarmPlayer.snooze(this) }
        root.addView(snoozeBtn, LinearLayout.LayoutParams(-1, px(58)).apply { topMargin = px(12) })
        root.addView(bigButton("Durdur ve mesajı aç", false) { stopAndOpen() },
            LinearLayout.LayoutParams(-1, px(58)).apply { topMargin = px(12) })

        setContentView(root)
        AlarmPlayer.onStop = finisher
    }

    override fun onResume() {
        super.onResume()
        if (!AlarmPlayer.isPlaying) {
            finish()
            return
        }
        clockView.text = SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())
        titleView.text = AlarmPlayer.title
        reasonView.text = AlarmPlayer.reason
        val sm = AlarmPlayer.currentRule?.snoozeMin ?: 0
        snoozeBtn.visibility = if (sm > 0) View.VISIBLE else View.GONE
        snoozeBtn.text = "💤  $sm dk ertele"
    }

    private fun stopAndOpen() {
        val pi = AlarmPlayer.openIntent
        val pkgs = AlarmPlayer.currentRule?.packages.orEmpty()
        AlarmPlayer.stop(this)
        var opened = false
        if (pi != null) {
            try {
                val opts = ActivityOptions.makeBasic()
                if (Build.VERSION.SDK_INT >= 34) {
                    opts.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                }
                pi.send(this, 0, null, null, null, null, opts.toBundle())
                opened = true
            } catch (_: Exception) {}
        }
        if (!opened) {
            for (pkg in pkgs) {
                val launch = packageManager.getLaunchIntentForPackage(pkg) ?: continue
                startActivity(launch)
                break
            }
        }
        finish()
    }

    override fun onDestroy() {
        pulse?.cancel()
        if (AlarmPlayer.onStop === finisher) AlarmPlayer.onStop = null
        super.onDestroy()
    }
}
