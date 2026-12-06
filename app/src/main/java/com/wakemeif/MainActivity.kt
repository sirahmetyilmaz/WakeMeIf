package com.wakemeif

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Date

class MainActivity : BaseActivity() {
    private lateinit var store: Store
    private lateinit var ui: Ui
    private lateinit var heroStatus: TextView
    private lateinit var masterSw: Switch
    private lateinit var setup: Ui
    private lateinit var rulesBox: LinearLayout
    private lateinit var seen: Ui
    private lateinit var logBox: LinearLayout
    private val fmt by lazy { shortDateTimeFormat(this) }

    private data class Perm(val ok: Boolean, val title: String, val desc: String, val open: () -> Unit)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        ui = Ui(this, Ui.scrollRoot(this))

        buildHero()

        setup = ui.section(getString(R.string.section_setup))

        ui.sectionTitle(getString(R.string.section_rules))
        rulesBox = ui.container()
        ui.primaryButton(getString(R.string.add_rule), top = 10) {
            val r = Rule(name = getString(R.string.new_rule))
            store.upsert(r)
            openRule(r.id)
        }

        seen = ui.section(getString(R.string.section_watched))

        ui.sectionTitle(getString(R.string.section_history))
        logBox = ui.container()
        ui.secondaryButton(getString(R.string.clear_history), top = 10) {
            AlertDialog.Builder(this)
                .setMessage(R.string.clear_history_confirm)
                .setPositiveButton(R.string.delete) { _, _ -> store.clearLog(); renderLog() }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        ui.text(getString(R.string.privacy_footer), 12f, ui.c.textDim, top = 28).gravity =
            Gravity.CENTER_HORIZONTAL
    }

    override fun onResume() {
        super.onResume()
        renderSetup()
        renderRules()
        renderSeen()
        renderLog()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        renderSetup()
    }

    // ---------------- header card ----------------
    private fun buildHero() {
        val c = ui.c
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.gradient(c.primary, c.primary2, 26)
            setPadding(ui.px(20), ui.px(20), ui.px(20), ui.px(16))
            elevation = ui.px(4).toFloat()
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(ImageView(this).apply {
            setImageDrawable(getDrawable(R.mipmap.ic_launcher))
            background = ui.rounded(0x33FFFFFF, 20)
            setPadding(ui.px(2), ui.px(2), ui.px(2), ui.px(2))
        }, LinearLayout.LayoutParams(ui.px(60), ui.px(60)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(14), 0, 0, 0)
        }
        titles.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 28f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })
        titles.addView(TextView(this).apply {
            text = getString(R.string.tagline)
            textSize = 14f
            setTextColor(0xDDFFFFFF.toInt())
        })
        top.addView(titles, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        top.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_settings)
            contentDescription = getString(R.string.settings)
            setPadding(ui.px(10), ui.px(10), ui.px(10), ui.px(10))
            background = ui.ripple(ui.rounded(0x26FFFFFF, 40), 40, 0x44FFFFFF)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(ui.px(44), ui.px(44)))
        hero.addView(top)

        heroStatus = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            background = ui.rounded(0x33FFFFFF, 40)
            setPadding(ui.px(14), ui.px(8), ui.px(14), ui.px(8))
        }
        hero.addView(heroStatus, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = ui.px(16) })

        masterSw = Switch(this).apply {
            text = getString(R.string.alarms_enabled)
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            isChecked = store.masterEnabled
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, 0xFFDDDDEE.toInt()))
            trackTintList = ColorStateList(states, intArrayOf(c.accent, 0x55FFFFFF))
            setOnCheckedChangeListener { _, v ->
                store.masterEnabled = v
                renderSetup()
            }
        }
        hero.addView(masterSw, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = ui.px(12)
        })
        ui.add(hero, 4)
    }

    // ---------------- setup ----------------
    private fun perms(): List<Perm> {
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        val list = mutableListOf<Perm>()
        list += Perm(
            nm.isNotificationListenerAccessGranted(ComponentName(this, MessageListenerService::class.java)),
            getString(R.string.perm_listener_title), getString(R.string.perm_listener_desc),
        ) { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        if (Build.VERSION.SDK_INT >= 33) {
            list += Perm(
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                getString(R.string.perm_post_title), getString(R.string.perm_post_desc),
            ) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
        }
        list += Perm(
            pm.isIgnoringBatteryOptimizations(packageName),
            getString(R.string.perm_battery_title), getString(R.string.perm_battery_desc),
        ) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        if (Build.VERSION.SDK_INT >= 34) {
            list += Perm(
                nm.canUseFullScreenIntent(),
                getString(R.string.perm_fullscreen_title), getString(R.string.perm_fullscreen_desc),
            ) { startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName"))) }
        }
        return list
    }

    private fun renderSetup() {
        val p = perms()
        val missing = p.filter { !it.ok }
        val activeRules = store.rules().count { it.enabled }
        heroStatus.text = when {
            missing.isNotEmpty() -> resources.getQuantityString(R.plurals.status_missing_perms, missing.size, missing.size)
            !store.masterEnabled -> getString(R.string.status_paused)
            store.isPaused() -> getString(
                R.string.status_paused_until,
                android.text.format.DateFormat.getTimeFormat(this).format(Date(store.pausedUntil)),
            )
            activeRules == 0 -> getString(R.string.status_no_rules)
            else -> resources.getQuantityString(R.plurals.status_on, activeRules, activeRules)
        }
        // While paused from the Quick Settings tile, tapping the status resumes alarms.
        if (store.isPaused()) {
            heroStatus.setOnClickListener {
                store.pausedUntil = 0L
                Toast.makeText(this, R.string.resumed, Toast.LENGTH_SHORT).show()
                renderSetup()
            }
        } else {
            heroStatus.setOnClickListener(null)
            heroStatus.isClickable = false
        }

        setup.root.removeAllViews()
        if (missing.isEmpty()) {
            setup.text(getString(R.string.all_perms_ok), 16f, setup.c.success, bold = true)
        } else {
            for (perm in missing) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                texts.addView(TextView(this).apply {
                    text = "❌  ${perm.title}"
                    textSize = 15f
                    setTextColor(setup.c.text)
                    setTypeface(typeface, Typeface.BOLD)
                })
                texts.addView(TextView(this).apply {
                    text = perm.desc
                    textSize = 13f
                    setTextColor(setup.c.textDim)
                })
                row.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                row.addView(android.widget.Button(this).apply {
                    text = getString(R.string.open)
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, Typeface.BOLD)
                    background = setup.ripple(setup.gradient(setup.c.primary, setup.c.primary2, 12), 12, 0x44FFFFFF)
                    stateListAnimator = null
                    setOnClickListener { perm.open() }
                }, LinearLayout.LayoutParams(setup.px(72), setup.px(42)))
                setup.add(row, 12)
            }
        }
        setup.note(getString(R.string.setup_note, getString(R.string.app_name)), top = 12)
    }

    // ---------------- rules ----------------
    private fun openRule(id: Long) {
        startActivity(Intent(this, RuleEditActivity::class.java).putExtra("id", id))
    }

    private fun renderRules() {
        rulesBox.removeAllViews()
        val rules = store.rules()
        val box = Ui(this, rulesBox)
        if (rules.isEmpty()) box.note(getString(R.string.no_rules_yet))
        for (r in rules) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ui.px(16), ui.px(14), ui.px(10), ui.px(14))
                background = ui.ripple(ui.rounded(ui.c.surface, 20, ui.c.stroke), 20)
                isClickable = true
                setOnClickListener { openRule(r.id) }
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                alpha = if (r.enabled) 1f else 0.5f
            }
            val icons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            r.packages.take(4).forEach { pkg ->
                icons.addView(ui.appIcon(pkg, 26).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = ui.px(6)
                })
            }
            if (r.packages.size > 4) icons.addView(TextView(this).apply {
                text = "+${r.packages.size - 4}"
                setTextColor(ui.c.textDim)
                gravity = Gravity.CENTER_VERTICAL
            })
            texts.addView(icons)
            texts.addView(TextView(this).apply {
                text = r.name
                textSize = 17f
                setTextColor(ui.c.text)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, ui.px(8), 0, ui.px(2))
            })
            texts.addView(TextView(this).apply {
                text = summary(r)
                textSize = 13f
                setTextColor(ui.c.textDim)
                setLineSpacing(0f, 1.15f)
            })
            card.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            card.addView(Switch(this).apply {
                isChecked = r.enabled
                setOnCheckedChangeListener { _, v ->
                    store.rule(r.id)?.let { it.enabled = v; store.upsert(it) }
                    texts.alpha = if (v) 1f else 0.5f
                    renderSeen()
                    renderSetup()
                }
            })
            box.add(card, 10)
        }
    }

    private fun summary(r: Rule): String {
        val kw = Matcher.splitList(r.keywords).size
        val ct = Matcher.splitList(r.contacts).size
        val kwText = resources.getQuantityString(R.plurals.summary_keywords, kw, kw)
        val ctText = resources.getQuantityString(R.plurals.summary_contacts, ct, ct)
        val match = when {
            kw > 0 && ct > 0 ->
                "$kwText ${getString(if (r.requireBoth) R.string.summary_and else R.string.summary_or)} $ctText"
            kw > 0 -> kwText
            ct > 0 -> ctText
            else -> getString(R.string.summary_nothing)
        }
        val ex = Matcher.splitList(r.excludeKeywords).size
        val exText = if (ex > 0) " • " + resources.getQuantityString(R.plurals.summary_excluded, ex, ex) else ""
        val apps = if (r.packages.isEmpty()) getString(R.string.summary_no_apps) + "\n" else ""
        val time = if (r.windowEnabled) "🕑 ${r.windowStart}–${r.windowEnd}" else getString(R.string.summary_any_time)
        val days = if (r.days == Rule.ALL_DAYS) "" else " • " +
            resources.getStringArray(R.array.day_short).filterIndexed { i, _ -> (r.days and (1 shl i)) != 0 }.joinToString(" ")
        return "$apps$match$exText • $time$days"
    }

    // ---------------- watched apps ----------------
    private fun renderSeen() {
        seen.root.removeAllViews()
        val pkgs = store.rules().filter { it.enabled }.flatMap { it.packages }.distinct()
        if (pkgs.isEmpty()) {
            seen.note(getString(R.string.no_active_rules))
            return
        }
        seen.note(getString(R.string.watched_note), top = 0)
        for (p in pkgs) {
            val t = store.seen(p)
            seen.iconRow(p, Store.appLabel(this, p), if (t > 0) fmt.format(Date(t)) else getString(R.string.never))
        }
    }

    // ---------------- history ----------------
    private fun renderLog() {
        logBox.removeAllViews()
        val box = Ui(this, logBox)
        val logs = store.logs()
        if (logs.isEmpty()) {
            box.section().note(getString(R.string.history_empty), top = 0)
            return
        }
        for (entry in logs.take(20)) {
            val lines = entry.split('\n', limit = 2)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ui.px(14), ui.px(12), ui.px(14), ui.px(12))
                background = ui.rounded(ui.c.surface, 16, ui.c.stroke)
            }
            card.addView(TextView(this).apply {
                text = "🔔  " + lines[0]
                textSize = 13f
                setTextColor(ui.c.primary)
                setTypeface(typeface, Typeface.BOLD)
            })
            if (lines.size > 1) card.addView(TextView(this).apply {
                text = lines[1]
                textSize = 13f
                setTextColor(ui.c.text)
                setPadding(0, ui.px(4), 0, 0)
                maxLines = 4
            })
            box.add(card, 8)
        }
    }
}
