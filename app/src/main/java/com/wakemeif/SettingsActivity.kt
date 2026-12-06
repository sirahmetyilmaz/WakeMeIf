package com.wakemeif

import android.app.AlertDialog
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Language, theme, quick pause, rule backup and "about". */
class SettingsActivity : BaseActivity() {
    private lateinit var store: Store
    private lateinit var ui: Ui

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        ui = Ui(this, Ui.scrollRoot(this))
        val c = ui.c

        // ---- top bar ----
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(TextView(this).apply {
            text = "←"
            textSize = 26f
            setTextColor(c.text)
            contentDescription = getString(R.string.back)
            setPadding(ui.px(4), 0, ui.px(16), ui.px(4))
            setOnClickListener { finish() }
        })
        bar.addView(TextView(this).apply {
            text = getString(R.string.settings)
            textSize = 24f
            setTextColor(c.text)
            setTypeface(typeface, Typeface.BOLD)
        })
        ui.add(bar, 0)

        // ---- language ----
        val lang = ui.section(getString(R.string.settings_language))
        choiceRow(
            lang,
            listOf(getString(R.string.option_system), "English", "Türkçe"),
            Appearance.LANGUAGES.indexOf(store.language).coerceAtLeast(0),
        ) { i ->
            store.language = Appearance.LANGUAGES[i]
            recreate()
        }
        lang.note(getString(R.string.language_note, getString(R.string.app_name)), top = 10)

        // ---- theme ----
        val theme = ui.section(getString(R.string.settings_theme))
        choiceRow(
            theme,
            listOf(getString(R.string.option_system), getString(R.string.theme_light), getString(R.string.theme_dark)),
            store.theme,
        ) { i ->
            store.theme = i
            recreate()
        }

        // ---- quick pause ----
        val pause = ui.section(getString(R.string.settings_pause))
        val durations = listOf(30, 60, 120, 240)
        choiceRow(
            pause,
            listOf(R.string.pause_30m, R.string.pause_1h, R.string.pause_2h, R.string.pause_4h).map(::getString),
            durations.indexOf(store.pauseMinutes).coerceAtLeast(0),
        ) { i ->
            store.pauseMinutes = durations[i]
            recreate()
        }
        pause.note(getString(R.string.pause_note), top = 10)
        if (Build.VERSION.SDK_INT >= 33) {
            pause.secondaryButton(getString(R.string.add_tile), top = 12) {
                getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(this, PauseTileService::class.java),
                    getString(R.string.app_name),
                    Icon.createWithResource(this, R.drawable.ic_stat),
                    mainExecutor,
                ) { }
            }
        }

        // ---- backup ----
        val backup = ui.section(getString(R.string.settings_backup))
        backup.note(getString(R.string.backup_note), top = 0)
        backup.secondaryButton(getString(R.string.export_rules), top = 12) { exportRules() }
        backup.secondaryButton(getString(R.string.import_rules)) { importRules() }

        // ---- about ----
        val about = ui.section(getString(R.string.settings_about))
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: Exception) {
            "?"
        }
        about.text(getString(R.string.app_name), 17f, bold = true, top = 0)
        about.note(getString(R.string.about_version, version))
        about.note(getString(R.string.about_privacy), top = 10)
        about.secondaryButton(getString(R.string.about_source), top = 12) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.source_url))))
            } catch (_: Exception) {}
        }
    }

    /** Single-choice pill buttons. */
    private fun choiceRow(target: Ui, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        labels.forEachIndexed { i, label ->
            val pill = TextView(this).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { if (i != selected) onPick(i) }
            }
            ui.stylePill(pill, i == selected)
            row.addView(pill, LinearLayout.LayoutParams(0, ui.px(44), 1f).apply {
                marginStart = ui.px(3); marginEnd = ui.px(3)
            })
        }
        target.add(row, 0)
    }

    // ---------------- backup ----------------
    @Suppress("DEPRECATION")
    private fun exportRules() {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "wakemeif-rules.json")
        }
        try {
            startActivityForResult(i, REQ_EXPORT)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.backup_failed, Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun importRules() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*" // some file managers don't report .json files as application/json
        }
        try {
            startActivityForResult(i, REQ_IMPORT)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.backup_failed, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_EXPORT -> writeBackup(uri)
            REQ_IMPORT -> readBackup(uri)
        }
    }

    private fun writeBackup(uri: Uri) {
        try {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(store.exportJson().toByteArray()) }
            val n = store.rules().size
            Toast.makeText(this, resources.getQuantityString(R.plurals.rules_exported, n, n), Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, R.string.backup_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun readBackup(uri: Uri) {
        val text = try {
            contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (_: Exception) {
            Toast.makeText(this, R.string.backup_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val rules = Store.parseBackup(text)
        if (rules == null) {
            Toast.makeText(this, R.string.import_invalid, Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setMessage(resources.getQuantityString(R.plurals.import_confirm, rules.size, rules.size))
            .setPositiveButton(R.string.import_replace) { _, _ ->
                store.replaceRules(rules)
                Toast.makeText(
                    this,
                    resources.getQuantityString(R.plurals.rules_imported, rules.size, rules.size),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        private const val REQ_EXPORT = 20
        private const val REQ_IMPORT = 21
    }
}
