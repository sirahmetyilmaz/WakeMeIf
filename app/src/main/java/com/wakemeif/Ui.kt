package com.wakemeif

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Locale

/** Short localized date + time: "6 Dec 14:30" / "6 Ara 14:30" (respects the 12/24-hour setting). */
fun shortDateTimeFormat(ctx: Context): SimpleDateFormat {
    val loc = Appearance.locale(ctx)
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(loc, "dMMMjjmm"), loc)
}

/** Light/dark theme colors (res/values and res/values-night). */
class Palette(ctx: Context) {
    val bg = ctx.getColor(R.color.bg)
    val surface = ctx.getColor(R.color.surface)
    val surface2 = ctx.getColor(R.color.surface2)
    val text = ctx.getColor(R.color.text)
    val textDim = ctx.getColor(R.color.text_dim)
    val primary = ctx.getColor(R.color.primary)
    val primary2 = ctx.getColor(R.color.primary2)
    val accent = ctx.getColor(R.color.accent)
    val success = ctx.getColor(R.color.success)
    val danger = ctx.getColor(R.color.danger)
    val stroke = ctx.getColor(R.color.stroke)
}

/** Helpers for building the UI in code, without any library. */
class Ui(val a: Activity, val root: LinearLayout) {
    val c = Palette(a)
    private val dp = a.resources.displayMetrics.density
    fun px(v: Int) = (v * dp).toInt()
    fun full(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(top) }

    // ---- shapes ----
    fun rounded(color: Int, radius: Int = 16, strokeColor: Int? = null) = GradientDrawable().apply {
        cornerRadius = px(radius).toFloat()
        setColor(color)
        if (strokeColor != null) setStroke(px(1), strokeColor)
    }

    fun gradient(c1: Int, c2: Int, radius: Int = 20) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
            cornerRadius = px(radius).toFloat()
        }

    fun ripple(content: Drawable, radius: Int = 14, rippleColor: Int = 0x22000000) =
        RippleDrawable(ColorStateList.valueOf(rippleColor), content, rounded(Color.WHITE, radius))

    fun <T : View> add(v: T, top: Int = 8): T {
        root.addView(v, full(if (root.childCount == 0) 0 else top))
        return v
    }

    // ---- sections ----
    fun sectionTitle(t: String) = add(TextView(a).apply {
        text = t.uppercase(a.resources.configuration.locales[0]) // locale-aware: Turkish i -> İ
        textSize = 12f
        letterSpacing = 0.1f
        setTextColor(c.primary)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(px(6), 0, 0, 0)
    }, 26)

    /** A card with an optional title; returns a Ui for adding content inside it. */
    fun section(title: String? = null): Ui {
        if (title != null) sectionTitle(title)
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(14), px(16), px(16))
            background = rounded(c.surface, 20, c.stroke)
        }
        add(card, if (title != null) 8 else 12)
        return Ui(a, card)
    }

    fun container(top: Int = 8): LinearLayout =
        add(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }, top)

    // ---- text ----
    fun text(t: CharSequence = "", size: Float = 15f, color: Int = c.text, bold: Boolean = false, top: Int = 8) =
        add(TextView(a).apply {
            text = t
            textSize = size
            setTextColor(color)
            setLineSpacing(0f, 1.2f)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }, top)

    fun note(t: String, top: Int = 4) = text(t, 13f, c.textDim, top = top)
    fun label(t: String) = text(t, 13f, c.textDim, bold = true, top = 16)

    // ---- buttons ----
    private fun styledButton(t: String, bg: Drawable, fg: Int, top: Int, onClick: () -> Unit) = add(Button(a).apply {
        text = t
        isAllCaps = false
        textSize = 15f
        setTextColor(fg)
        background = bg
        stateListAnimator = null
        minHeight = px(50)
        setPadding(px(16), 0, px(16), 0)
        setTypeface(typeface, Typeface.BOLD)
        setOnClickListener { onClick() }
    }, top)

    fun primaryButton(t: String, top: Int = 12, onClick: () -> Unit) =
        styledButton(t, ripple(gradient(c.primary, c.primary2, 14), 14, 0x44FFFFFF), Color.WHITE, top, onClick)

    fun secondaryButton(t: String, top: Int = 8, onClick: () -> Unit) =
        styledButton(t, ripple(rounded(c.surface2, 14), 14), c.text, top, onClick)

    fun dangerButton(t: String, top: Int = 8, onClick: () -> Unit) =
        styledButton(t, ripple(rounded(Color.TRANSPARENT, 14, c.danger), 14), c.danger, top, onClick)

    // ---- inputs ----
    fun switch(t: String, checked: Boolean, top: Int = 8, onChange: ((Boolean) -> Unit)? = null) = add(Switch(a).apply {
        text = t
        textSize = 15f
        setTextColor(c.text)
        isChecked = checked
        minHeight = px(44)
        if (onChange != null) setOnCheckedChangeListener { _, v -> onChange(v) }
    }, top)

    fun edit(value: String, hint: String, lines: Int = 1, numeric: Boolean = false, top: Int = 8) = add(EditText(a).apply {
        setText(value)
        this.hint = hint
        textSize = 15f
        setTextColor(c.text)
        setHintTextColor(c.textDim)
        background = rounded(c.surface2, 12)
        setPadding(px(14), px(12), px(14), px(12))
        when {
            numeric -> { inputType = InputType.TYPE_CLASS_NUMBER; isSingleLine = true }
            lines > 1 -> {
                minLines = lines
                gravity = Gravity.TOP or Gravity.START
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            }
            else -> isSingleLine = true
        }
    }, top)

    /** Selectable pill button (weekdays, settings choices). */
    fun stylePill(v: TextView, selected: Boolean) {
        v.background = if (selected) gradient(c.primary, c.primary2, 40) else rounded(c.surface2, 40)
        v.setTextColor(if (selected) Color.WHITE else c.text)
    }

    fun appIcon(pkg: String, sizeDp: Int): ImageView = ImageView(a).apply {
        try {
            setImageDrawable(a.packageManager.getApplicationIcon(pkg))
        } catch (_: Exception) {
            setImageResource(R.drawable.ic_stat)
            setColorFilter(c.textDim)
        }
        layoutParams = LinearLayout.LayoutParams(px(sizeDp), px(sizeDp))
    }

    /** Row with an app icon, a title and optional small text on the right */
    fun iconRow(pkg: String, title: String, right: String? = null, top: Int = 10): LinearLayout {
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(appIcon(pkg, 28))
        row.addView(TextView(a).apply {
            text = title
            textSize = 15f
            setTextColor(c.text)
            setPadding(px(12), 0, px(8), 0)
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (right != null) row.addView(TextView(a).apply {
            text = right
            textSize = 13f
            setTextColor(c.textDim)
        })
        return add(row, top)
    }

    companion object {
        fun scrollRoot(a: Activity): LinearLayout {
            val p = Palette(a)
            val d = a.resources.displayMetrics.density
            val root = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (48 * d).toInt())
            }
            a.setContentView(ScrollView(a).apply {
                setBackgroundColor(p.bg)
                fitsSystemWindows = true
                isFillViewport = true
                addView(root)
            })
            return root
        }
    }
}
