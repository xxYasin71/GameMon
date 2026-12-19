package com.gamemon.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** Ayarlardaki temaya ve ölçülere göre kodla görünüm üretir. */
class Ui(private val ctx: Context, private val s: Cfg) {

    val c: Colors = s.colors
    private val density = ctx.resources.displayMetrics.density
    val base: Float = s.uiText.toFloat()

    fun dp(v: Int): Int = (v * density + 0.5f).toInt()

    fun rounded(fill: Int, radiusDp: Int, stroke: Int = 0, strokeDp: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.RECTANGLE
        g.cornerRadius = dp(radiusDp).toFloat()
        g.setColor(fill)
        if (strokeDp > 0) g.setStroke(dp(strokeDp), stroke)
        return g
    }

    /** w/h piksel (MATCH_PARENT/WRAP_CONTENT olabilir); kenar boşlukları dp. */
    fun lp(
        w: Int = ViewGroup.LayoutParams.MATCH_PARENT,
        h: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
        l: Int = 0,
        t: Int = 0,
        r: Int = 0,
        b: Int = 0,
        weight: Float = 0f
    ): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.setMargins(dp(l), dp(t), dp(r), dp(b))
        return p
    }

    fun vbox(): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        return l
    }

    fun hbox(): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.HORIZONTAL
        l.gravity = Gravity.CENTER_VERTICAL
        return l
    }

    fun text(t: CharSequence, size: Float = base, color: Int = c.primary, bold: Boolean = false): TextView {
        val tv = TextView(ctx)
        tv.text = t
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        tv.setTextColor(color)
        if (bold) tv.setTypeface(tv.typeface, Typeface.BOLD)
        return tv
    }

    fun dim(t: CharSequence): TextView {
        val tv = text(t, base - 1f, c.dim)
        tv.setLineSpacing(0f, 1.15f)
        return tv
    }

    fun card(): LinearLayout {
        val l = vbox()
        l.background = rounded(c.card, 14, c.stroke, 1)
        l.setPadding(dp(16), dp(16), dp(16), dp(16))
        return l
    }

    fun sectionHeader(title: String, expanded: Boolean, onClick: () -> Unit): TextView {
        val tv = text((if (expanded) "▾  " else "▸  ") + title, base + 2f, c.accent, true)
        tv.setPadding(0, dp(14), 0, dp(10))
        tv.setOnClickListener { onClick() }
        return tv
    }

    /** primary: ana işlem düğmesi (dolu, daha yüksek). Diğerleri ayardaki stile uyar. */
    fun button(label: String, primary: Boolean = false, onClick: () -> Unit): Button {
        val filled = primary || s.btnFilled
        val fill = if (primary) c.primary else c.accent
        val fg = if (filled) Colors.on(fill) else c.accent
        val h = if (primary) s.btnH + 14 else s.btnH
        val b = Button(ctx)
        b.text = label
        b.isAllCaps = false
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (primary) s.btnText + 2f else s.btnText.toFloat())
        b.setTextColor(fg)
        if (primary) b.setTypeface(b.typeface, Typeface.BOLD)
        b.stateListAnimator = null
        b.minWidth = 0
        b.minimumWidth = 0
        b.minHeight = dp(h)
        b.minimumHeight = dp(h)
        b.setPadding(dp(14), 0, dp(14), 0)
        val shape = if (filled) rounded(fill, s.btnR) else rounded(0, s.btnR, c.accent, 1)
        val mask = rounded(Color.WHITE, s.btnR)
        b.background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape, mask)
        b.setOnClickListener { onClick() }
        return b
    }

    /** ▲ ▼ gibi küçük düğmeler. */
    fun iconButton(label: String, enabled: Boolean, onClick: () -> Unit): Button {
        val b = Button(ctx)
        b.text = label
        b.isAllCaps = false
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, base + 1f)
        b.setTextColor(c.accent)
        b.stateListAnimator = null
        b.minWidth = 0
        b.minimumWidth = 0
        b.minHeight = dp(40)
        b.minimumHeight = dp(40)
        b.setPadding(dp(12), 0, dp(12), 0)
        b.background = rounded(0, s.btnR.coerceAtMost(12), c.stroke, 1)
        b.isEnabled = enabled
        b.alpha = if (enabled) 1f else 0.3f
        b.setOnClickListener { onClick() }
        return b
    }

    fun stylePill(tv: TextView, on: Boolean) {
        tv.text = if (on) "AÇIK" else "KAPALI"
        tv.setTextColor(if (on) Colors.on(c.primary) else c.dim)
        tv.background = rounded(if (on) c.primary else 0, 8, if (on) c.primary else c.stroke, 1)
    }

    /** Sistemin Switch bileşenine bağlı kalmadan çizilen AÇIK/KAPALI düğmesi. */
    fun pill(on: Boolean): TextView {
        val tv = TextView(ctx)
        tv.gravity = Gravity.CENTER
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, base - 1f)
        tv.minWidth = dp(68)
        tv.minHeight = dp(34)
        tv.setPadding(dp(10), dp(4), dp(10), dp(4))
        stylePill(tv, on)
        return tv
    }

    /** Satırın herhangi bir yerine dokunmak değeri değiştirir. */
    fun toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = hbox()
        row.minimumHeight = dp(44)
        val p = pill(checked)
        var state = checked
        row.addView(text(label, base, c.primary), lp(w = 0, weight = 1f, r = 10))
        row.addView(p)
        row.setOnClickListener {
            state = !state
            stylePill(p, state)
            onChange(state)
        }
        return row
    }

    /**
     * [onChange] sürüklerken sürekli, [onDone] parmak kalkınca bir kez çağrılır.
     * Arayüzü yeniden kuran değişiklikler yalnızca [onDone]'da yapılmalı (yoksa sürükleme kesilir).
     */
    fun slider(
        title: (Int) -> String,
        lo: Int,
        hi: Int,
        value: Int,
        onChange: (Int) -> Unit,
        onDone: (() -> Unit)? = null
    ): View {
        val box = vbox()
        val v0 = value.coerceIn(lo, hi)
        val tv = text(title(v0), base, c.primary)
        val sb = SeekBar(ctx)
        sb.max = hi - lo
        sb.progress = v0 - lo
        sb.progressTintList = ColorStateList.valueOf(c.primary)
        sb.thumbTintList = ColorStateList.valueOf(c.primary)
        sb.progressBackgroundTintList = ColorStateList.valueOf(c.stroke)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = progress + lo
                tv.text = title(v)
                if (fromUser) onChange(v)
            }

            override fun onStartTrackingTouch(bar: SeekBar?) {}

            override fun onStopTrackingTouch(bar: SeekBar?) {
                onDone?.invoke()
            }
        })
        box.addView(tv)
        box.addView(sb, lp(t = 2))
        return box
    }

    fun segment(options: List<String>, selected: Int, onSelect: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        for ((i, label) in options.withIndex()) {
            val on = i == selected
            val tv = TextView(ctx)
            tv.text = label
            tv.gravity = Gravity.CENTER
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, base)
            tv.setTextColor(if (on) Colors.on(c.primary) else c.primary)
            tv.minHeight = dp(s.btnH - 4)
            tv.setPadding(dp(6), dp(4), dp(6), dp(4))
            tv.background = rounded(if (on) c.primary else 0, s.btnR.coerceAtMost(16), c.stroke, 1)
            tv.setOnClickListener { onSelect(i) }
            row.addView(tv, lp(w = 0, weight = 1f, r = if (i == options.size - 1) 0 else 6))
        }
        return row
    }

    fun colorRow(label: String, color: Int, onClick: () -> Unit): LinearLayout {
        val row = hbox()
        row.minimumHeight = dp(44)
        row.addView(text(label, base, c.primary), lp(w = 0, weight = 1f))
        row.addView(text(String.format("#%06X", color and 0xFFFFFF), base - 2f, c.dim), lp(r = 10))
        val sw = View(ctx)
        sw.background = rounded(color or Color.BLACK, 6, c.dim, 1)
        row.addView(sw, lp(w = dp(36), h = dp(24)))
        row.setOnClickListener { onClick() }
        return row
    }
}
