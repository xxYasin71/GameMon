package com.gamemon.app

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

/** Bir ölçüm turunun tüm girdileri. */
class Readings(
    val sample: Sample?,
    val ramPct: Int,
    val ramGb: Float,
    val batC: Float?,
    val batPct: Int?,
    val fpsWarn: Boolean
)

/** Yüzen pencerenin (ve ayarlardaki önizlemenin) metnini ve görünümünü üretir. */
object Render {

    private class Piece(
        val m: Metric,
        val text: String,
        val warn: Boolean,
        val dim: Boolean,
        val note: String?
    )

    private fun f(fmt: String, vararg a: Any): String = String.format(Locale.US, fmt, *a)

    /** Pencerede görünen etiket: kullanıcının verdiği ad, yoksa varsayılan (düzene göre). */
    fun labelOf(m: Metric, c: Cfg): String =
        c.names[m.key] ?: if (c.layout == 1) m.fullLabel else m.label

    private fun hot(v: Float?, limit: Int): Boolean = v != null && v >= limit

    private fun pct(v: Int?) = if (v == null) " --%" else f("%3d%%", v)
    private fun ghz(mhz: Int?) = if (mhz == null) " --G" else f("%.1fG", mhz / 1000f)
    private fun mhzStr(mhz: Int?) = if (mhz == null) "  --M" else f("%4dM", mhz)
    private fun temp(t: Float?) = if (t == null) "--°" else f("%2d°", t.roundToInt())

    /** Pencerenin boyut, yazı tipi, renk ve arka plan stilini ayarlara göre uygular. */
    fun style(tv: TextView, c: Cfg) {
        val d = tv.resources.displayMetrics.density
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, c.textSp.toFloat())
        tv.typeface = if (c.font == 1) Typeface.SANS_SERIF else Typeface.MONOSPACE
        tv.setTextColor(c.colors.primary)
        val bg = GradientDrawable()
        bg.cornerRadius = c.radiusDp * d
        bg.setColor(((c.opacity * 255 / 100) shl 24) or (c.colors.oBg and 0xFFFFFF))
        if (c.borderDp > 0) bg.setStroke((c.borderDp * d + 0.5f).toInt(), c.colors.oBorder)
        tv.background = bg
    }

    fun boot(text: String, c: Cfg): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        sb.append(text)
        sb.setSpan(ForegroundColorSpan(c.colors.primary), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return sb
    }

    /** Ayarlar ekranındaki önizleme için örnek veri. CPU sıcaklığı uyarı rengini göstermek için yüksek. */
    fun demo(): Readings = Readings(
        Sample(117.4f, null, 46, 2840, 77f, 63, 880, 49f, 39f),
        62, 7.4f, 38f, 76, false
    )

    private fun piece(m: Metric, c: Cfg, r: Readings): Piece? {
        val s = r.sample
        return when (m) {
            Metric.FPS -> {
                val fps = s?.fps
                if (fps == null) Piece(m, " --", false, false, s?.fpsNote)
                else Piece(m, f("%3d", fps.roundToInt()), r.fpsWarn, false, null)
            }
            Metric.FRAMETIME -> {
                val fps = s?.fps
                if (fps != null && fps > 0f) Piece(m, f("%.1fms", 1000f / fps), false, false, null) else null
            }
            Metric.CPU_LOAD -> {
                val v = s?.cpuPct
                Piece(m, pct(v), v != null && v >= c.thLoad, false, null)
            }
            Metric.CPU_FREQ -> Piece(m, ghz(s?.cpuMhz), false, false, null)
            Metric.CPU_TEMP -> Piece(m, temp(s?.cpuTemp), hot(s?.cpuTemp, c.thTemp), false, null)
            Metric.GPU_LOAD -> {
                val v = s?.gpuPct
                // Bazı telefonlar GPU yükünü kapatır; "--" yerine açıkça belirt.
                if (v == null && s != null) Piece(m, "yük yok", false, true, null)
                else Piece(m, pct(v), v != null && v >= c.thLoad, false, null)
            }
            Metric.GPU_FREQ -> Piece(m, mhzStr(s?.gpuMhz), false, false, null)
            Metric.GPU_TEMP -> Piece(m, temp(s?.gpuTemp), hot(s?.gpuTemp, c.thTemp), false, null)
            Metric.RAM_PCT -> Piece(m, pct(r.ramPct), r.ramPct >= c.thRam, false, null)
            Metric.RAM_GB -> Piece(m, f("%.1fG", r.ramGb), false, false, null)
            Metric.BAT_TEMP -> Piece(m, temp(r.batC), hot(r.batC, c.thBat), false, null)
            Metric.BAT_LEVEL -> Piece(m, pct(r.batPct), false, false, null)
            Metric.SKIN_TEMP -> Piece(m, temp(s?.skinTemp), hot(s?.skinTemp, c.thSkin), false, null)
        }
    }

    fun build(c: Cfg, root: Root.State, r: Readings): SpannableStringBuilder {
        val col = c.colors
        val sb = SpannableStringBuilder()

        fun put(text: String, color: Int, bold: Boolean = false) {
            val st = sb.length
            sb.append(text)
            sb.setSpan(ForegroundColorSpan(color), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (bold) sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        fun newLine() {
            if (sb.isNotEmpty()) sb.append('\n')
        }

        fun value(p: Piece) {
            when {
                p.dim -> put(p.text, col.dim)
                c.warnOn && p.warn -> put(p.text, col.warn, true)
                else -> put(p.text, col.primary, c.bold)
            }
            val n = p.note
            if (n != null) put("  $n", col.dim)
        }

        // Root gereken bir bilgi açıkken root yoksa nedenini en üstte göster.
        if (c.need != 0 && root != Root.State.GRANTED) {
            val msg = when (root) {
                Root.State.NO_SU -> "ROOT YOK (su bulunamadı)"
                Root.State.DENIED -> "ROOT İZNİ YOK"
                else -> "ROOT BEKLENİYOR…"
            }
            put(msg, col.warn, true)
        }

        val pieces = ArrayList<Piece>()
        for (m in c.visible) {
            val p = piece(m, c, r)
            if (p != null) pieces.add(p)
        }

        if (pieces.isEmpty()) {
            if (sb.isEmpty()) put("Bilgi seçilmedi", col.dim)
            return sb
        }

        if (c.layout == 1) {
            // Liste: her bilgi kendi satırında.
            for (p in pieces) {
                newLine()
                if (c.labels) put(labelOf(p.m, c) + " ", col.dim)
                value(p)
            }
        } else {
            // Gruplu / yatay: aynı gruptaki bilgiler yan yana, grup etiketi bir kez yazılır.
            val groups = LinkedHashMap<Int, ArrayList<Piece>>()
            for (p in pieces) groups.getOrPut(p.m.group) { ArrayList() }.add(p)

            var first = true
            for (list in groups.values) {
                if (c.layout == 2) {
                    if (sb.isEmpty()) {
                        // ilk parça
                    } else if (first) {
                        sb.append('\n')
                    } else {
                        put("  │  ", col.dim)
                    }
                } else {
                    newLine()
                }
                first = false

                var lastLabel: String? = null
                for ((i, p) in list.withIndex()) {
                    if (i > 0) sb.append(' ')
                    val lb = labelOf(p.m, c)
                    if (c.labels && lb != lastLabel) {
                        put("$lb ", col.dim)
                        lastLabel = lb
                    }
                    value(p)
                }
            }
        }
        return sb
    }
}
