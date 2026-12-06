package com.wakemeif

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Typeface
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class RuleEditActivity : BaseActivity() {
    private lateinit var store: Store
    private lateinit var rule: Rule
    private lateinit var ui: Ui
    private var deleted = false

    private lateinit var nameEdit: EditText
    private lateinit var enabledSw: Switch
    private lateinit var appsUi: Ui
    private lateinit var kwEdit: EditText
    private lateinit var ctEdit: EditText
    private lateinit var exEdit: EditText
    private lateinit var bothSw: Switch
    private lateinit var winSw: Switch
    private lateinit var startBtn: Button
    private lateinit var endBtn: Button
    private val dayPills = mutableListOf<TextView>()
    private val daySel = BooleanArray(7)
    private lateinit var soundBtn: Button
    private lateinit var volLabel: TextView
    private lateinit var volBar: SeekBar
    private lateinit var vibSw: Switch
    private lateinit var rampSw: Switch
    private lateinit var minEdit: EditText
    private lateinit var snoozeEdit: EditText

    private var packages = mutableSetOf<String>()
    private var windowStart = "02:00"
    private var windowEnd = "13:00"
    private var soundUri: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        rule = store.rule(intent.getLongExtra("id", -1)) ?: run { finish(); return }
        packages = rule.packages.toMutableSet()
        windowStart = rule.windowStart
        windowEnd = rule.windowEnd
        soundUri = rule.soundUri
        for (i in 0..6) daySel[i] = (rule.days and (1 shl i)) != 0

        ui = Ui(this, Ui.scrollRoot(this))
        val c = ui.c

        // ---- top bar ----
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(TextView(this).apply {
            text = "←"
            textSize = 26f
            setTextColor(c.text)
            setPadding(ui.px(4), 0, ui.px(16), ui.px(4))
            setOnClickListener { finish() }
        })
        bar.addView(TextView(this).apply {
            text = getString(R.string.edit_rule)
            textSize = 24f
            setTextColor(c.text)
            setTypeface(typeface, Typeface.BOLD)
        })
        ui.add(bar, 0)

        // ---- general ----
        val gen = ui.section(getString(R.string.section_general))
        gen.label(getString(R.string.rule_name)).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = 0 }
        nameEdit = gen.edit(rule.name, getString(R.string.rule_name_hint))
        enabledSw = gen.switch(getString(R.string.rule_enabled), rule.enabled, top = 12)

        // ---- apps ----
        val apps = ui.section(getString(R.string.section_apps))
        appsUi = Ui(this, apps.container(0))
        apps.secondaryButton(getString(R.string.pick_apps), top = 12) { pickApps() }

        // ---- matching ----
        val m = ui.section(getString(R.string.section_match))
        m.text(getString(R.string.keywords), 15f, bold = true, top = 0)
        m.note(getString(R.string.keywords_note))
        kwEdit = m.edit(rule.keywords, getString(R.string.keywords_hint), 4)
        m.secondaryButton(getString(R.string.add_suggested)) {
            val current = Matcher.splitList(kwEdit.text.toString())
            val currentNorm = current.map(Matcher::norm).toSet()
            val toAdd = Matcher.splitList(getString(R.string.default_keywords)).filter { Matcher.norm(it) !in currentNorm }
            if (toAdd.isEmpty()) {
                Toast.makeText(this, R.string.suggested_all_present, Toast.LENGTH_SHORT).show()
            } else {
                kwEdit.setText((current + toAdd).joinToString(", "))
                val msg = resources.getQuantityString(R.plurals.keywords_added, toAdd.size, toAdd.size)
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }

        m.text(getString(R.string.contacts), 15f, bold = true, top = 20)
        m.note(getString(R.string.contacts_note))
        ctEdit = m.edit(rule.contacts, getString(R.string.contacts_hint), 3)
        bothSw = m.switch(getString(R.string.require_both), rule.requireBoth, top = 12)
        m.note(getString(R.string.require_both_note))

        m.text(getString(R.string.exclude_keywords), 15f, bold = true, top = 20)
        m.note(getString(R.string.exclude_keywords_note))
        exEdit = m.edit(rule.excludeKeywords, getString(R.string.exclude_keywords_hint), 2)

        // ---- time ----
        val t = ui.section(getString(R.string.section_time))
        winSw = t.switch(getString(R.string.window_only), rule.windowEnabled, top = 0) { updateTimeButtons() }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        startBtn = timeButton { pickTime(true) }
        endBtn = timeButton { pickTime(false) }
        row.addView(startBtn, LinearLayout.LayoutParams(0, ui.px(56), 1f))
        row.addView(TextView(this).apply { text = "→"; textSize = 20f; setTextColor(c.textDim); setPadding(ui.px(12), 0, ui.px(12), 0) })
        row.addView(endBtn, LinearLayout.LayoutParams(0, ui.px(56), 1f))
        t.add(row, 10)
        t.note(getString(R.string.window_note))
        t.text(getString(R.string.days), 15f, bold = true, top = 16)
        val days = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val dayNames = resources.getStringArray(R.array.day_short)
        for (i in 0..6) {
            val pill = TextView(this).apply {
                text = dayNames[i]
                textSize = 13f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener {
                    daySel[i] = !daySel[i]
                    if (daySel.none { it }) daySel[i] = true // keep at least one day
                    ui.stylePill(this, daySel[i])
                }
            }
            ui.stylePill(pill, daySel[i])
            dayPills += pill
            days.addView(pill, LinearLayout.LayoutParams(0, ui.px(40), 1f).apply {
                marginStart = ui.px(2); marginEnd = ui.px(2)
            })
        }
        t.add(days, 8)

        // ---- alarm ----
        val al = ui.section(getString(R.string.section_alarm))
        soundBtn = al.secondaryButton("", top = 0) { pickSound() }
        volLabel = al.text("", 15f, bold = true, top = 16)
        volBar = SeekBar(this).apply {
            max = 90
            progress = rule.volume.coerceIn(10, 100) - 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) = updateVolLabel()
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        al.add(volBar, 4)
        rampSw = al.switch(getString(R.string.ramp), rule.ramp, top = 8)
        vibSw = al.switch(getString(R.string.vibrate), rule.vibrate, top = 4)

        val nums = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lu = Ui(this, left)
        val ru = Ui(this, right)
        lu.label(getString(R.string.ring_minutes)).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = 0 }
        minEdit = lu.edit(rule.minutes.toString(), "5", numeric = true, top = 6)
        ru.label(getString(R.string.snooze_minutes)).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = 0 }
        snoozeEdit = ru.edit(rule.snoozeMin.toString(), "5", numeric = true, top = 6)
        nums.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = ui.px(6) })
        nums.addView(right, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = ui.px(6) })
        al.add(nums, 14)

        // ---- actions ----
        ui.primaryButton(getString(R.string.save), top = 24) {
            save()
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
            finish()
        }
        ui.secondaryButton(getString(R.string.test)) {
            save()
            Toast.makeText(this, R.string.test_toast, Toast.LENGTH_LONG).show()
            val r = rule.copy()
            val title = getString(R.string.test_title, r.name)
            val reason = getString(R.string.test_reason)
            AlarmPlayer.schedule(this, r, title, reason, null, 10_000)
        }
        ui.secondaryButton(getString(R.string.duplicate)) {
            save()
            val copy = rule.copy(
                id = System.currentTimeMillis(),
                name = getString(R.string.copy_suffix, rule.name),
                packages = rule.packages.toMutableSet(),
            )
            store.upsert(copy)
            startActivity(Intent(this, RuleEditActivity::class.java).putExtra("id", copy.id))
            finish()
        }
        ui.dangerButton(getString(R.string.delete_rule)) {
            AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_rule_confirm, rule.name))
                .setPositiveButton(R.string.delete) { _, _ ->
                    deleted = true
                    store.delete(rule.id)
                    finish()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        updateAppsView()
        updateTimeButtons()
        updateSoundButton()
        updateVolLabel()
    }

    override fun onPause() {
        super.onPause()
        if (!deleted && ::nameEdit.isInitialized) save()
    }

    private fun timeButton(onClick: () -> Unit) = Button(this).apply {
        isAllCaps = false
        textSize = 15f
        stateListAnimator = null
        setTypeface(typeface, Typeface.BOLD)
        setOnClickListener { onClick() }
    }

    private fun save() {
        rule.name = nameEdit.text.toString().trim().ifEmpty { getString(R.string.default_rule_name) }
        rule.enabled = enabledSw.isChecked
        rule.packages = packages.toMutableSet()
        rule.keywords = kwEdit.text.toString()
        rule.contacts = ctEdit.text.toString()
        rule.excludeKeywords = exEdit.text.toString()
        rule.requireBoth = bothSw.isChecked
        rule.windowEnabled = winSw.isChecked
        rule.windowStart = windowStart
        rule.windowEnd = windowEnd
        var d = 0
        for (i in 0..6) if (daySel[i]) d = d or (1 shl i)
        rule.days = if (d == 0) Rule.ALL_DAYS else d
        rule.volume = volBar.progress + 10
        rule.ramp = rampSw.isChecked
        rule.vibrate = vibSw.isChecked
        rule.minutes = (minEdit.text.toString().toIntOrNull() ?: 5).coerceIn(1, 60)
        rule.snoozeMin = (snoozeEdit.text.toString().toIntOrNull() ?: 5).coerceIn(0, 60)
        rule.soundUri = soundUri
        store.upsert(rule)
    }

    private fun updateAppsView() {
        appsUi.root.removeAllViews()
        if (packages.isEmpty()) {
            appsUi.text(getString(R.string.no_apps_selected), 15f, appsUi.c.danger, bold = true, top = 0)
            return
        }
        packages.forEachIndexed { i, p ->
            appsUi.iconRow(p, Store.appLabel(this, p), top = if (i == 0) 0 else 12)
        }
    }

    @Suppress("DEPRECATION")
    private fun pickApps() {
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = packageManager.queryIntentActivities(launch, 0)
            .map { it.activityInfo.packageName }.distinct().filter { it != packageName }
        val labels = installed.associateWith { Store.appLabel(this, it) }
        val presets = Store.PRESETS.keys.filter { it in installed }
        val others = installed.filter { it !in Store.PRESETS }.sortedBy { labels[it]?.lowercase() }
        val missing = packages.filter { it !in installed }
        val order = presets + others + missing
        val names = order.map { p -> (if (p in Store.PRESETS) "⭐ " else "") + (labels[p] ?: Store.PRESETS[p] ?: p) }.toTypedArray()
        val checked = BooleanArray(order.size) { order[it] in packages }
        AlertDialog.Builder(this)
            .setTitle(R.string.apps_dialog_title)
            .setMultiChoiceItems(names, checked) { _, i, v -> checked[i] = v }
            .setPositiveButton(R.string.ok) { _, _ ->
                packages = order.filterIndexed { i, _ -> checked[i] }.toMutableSet()
                updateAppsView()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun updateTimeButtons() {
        val on = winSw.isChecked
        for ((btn, label, value) in listOf(
            Triple(startBtn, getString(R.string.window_start), windowStart),
            Triple(endBtn, getString(R.string.window_end), windowEnd),
        )) {
            btn.text = "$label\n$value"
            btn.background = if (on) ui.ripple(ui.gradient(ui.c.primary, ui.c.primary2, 14), 14, 0x44FFFFFF)
            else ui.ripple(ui.rounded(ui.c.surface2, 14), 14)
            btn.setTextColor(if (on) android.graphics.Color.WHITE else ui.c.textDim)
        }
    }

    private fun pickTime(start: Boolean) {
        val cur = Matcher.parseTime(if (start) windowStart else windowEnd) ?: 0
        TimePickerDialog(this, { _, h, mi ->
            val v = "%02d:%02d".format(h, mi)
            if (start) windowStart = v else windowEnd = v
            winSw.isChecked = true
            updateTimeButtons()
        }, cur / 60, cur % 60, true).show()
    }

    private fun updateVolLabel() {
        volLabel.text = getString(R.string.volume, volBar.progress + 10)
    }

    private fun updateSoundButton() {
        val name = soundUri?.let { u ->
            try {
                RingtoneManager.getRingtone(this, Uri.parse(u))?.getTitle(this)
            } catch (_: Exception) {
                null
            } ?: getString(R.string.selected_sound)
        } ?: getString(R.string.default_sound)
        soundBtn.text = "🎵  $name  ›"
    }

    @Suppress("DEPRECATION")
    private fun pickSound() {
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.alarm_sound))
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                soundUri?.let { Uri.parse(it) } ?: Settings.System.DEFAULT_ALARM_ALERT_URI,
            )
        }
        try {
            startActivityForResult(i, REQ_SOUND)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.sound_picker_failed, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_SOUND || resultCode != RESULT_OK) return
        val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        soundUri = if (uri == null || uri == Settings.System.DEFAULT_ALARM_ALERT_URI) null else uri.toString()
        updateSoundButton()
    }

    companion object {
        private const val REQ_SOUND = 10
    }
}
