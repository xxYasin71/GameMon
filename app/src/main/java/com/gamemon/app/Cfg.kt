package com.gamemon.app

import android.content.SharedPreferences

/** Tüm ayarların okunmuş, değişmez hali. */
class Cfg(
    val order: List<Metric>,
    val enabled: Set<Metric>,
    val layout: Int,
    val labels: Boolean,
    val names: Map<String, String>,
    val intervalMs: Int,
    val locked: Boolean,
    val opacity: Int,
    val textSp: Int,
    val radiusDp: Int,
    val borderDp: Int,
    val font: Int,
    val bold: Boolean,
    val warnOn: Boolean,
    val thTemp: Int,
    val thBat: Int,
    val thSkin: Int,
    val thLoad: Int,
    val thRam: Int,
    val thFps: Int,
    val theme: Int,
    val colors: Colors,
    val btnH: Int,
    val btnR: Int,
    val btnText: Int,
    val uiText: Int,
    val btnFilled: Boolean
) {
    val visible: List<Metric> = order.filter { it in enabled }
    val need: Int = visible.fold(0) { acc, m -> acc or m.need }

    companion object {
        val INTERVALS = intArrayOf(1000, 2000, 3000, 5000)

        /** Kullanıcının verdiği özel etiketler (boş olanlar yok sayılır). */
        private fun loadNames(p: SharedPreferences): Map<String, String> {
            val out = HashMap<String, String>()
            for (m in Metric.values()) {
                val v = p.getString(Prefs.NAME_PREFIX + m.key, null)?.trim()
                if (!v.isNullOrEmpty()) out[m.key] = v
            }
            return out
        }

        fun load(p: SharedPreferences): Cfg = Cfg(
            order = Metrics.parseOrder(p.getString(Prefs.ORDER, null)),
            enabled = Metrics.parseEnabled(p.getString(Prefs.ENABLED, null)),
            layout = p.getInt(Prefs.LAYOUT, 0).coerceIn(0, 2),
            labels = p.getBoolean(Prefs.LABELS, true),
            names = loadNames(p),
            intervalMs = p.getInt(Prefs.INTERVAL, 1000).coerceIn(500, 10000),
            locked = p.getBoolean(Prefs.LOCKED, false),
            opacity = p.getInt(Prefs.OPACITY, 65).coerceIn(10, 100),
            textSp = p.getInt(Prefs.TEXT_SIZE, 11).coerceIn(8, 20),
            radiusDp = p.getInt(Prefs.RADIUS, 10).coerceIn(0, 24),
            borderDp = p.getInt(Prefs.BORDER, 1).coerceIn(0, 4),
            font = p.getInt(Prefs.FONT, 0).coerceIn(0, 1),
            bold = p.getBoolean(Prefs.BOLD, false),
            warnOn = p.getBoolean(Prefs.WARN_ON, true),
            thTemp = p.getInt(Prefs.TH_TEMP, 75).coerceIn(40, 100),
            thBat = p.getInt(Prefs.TH_BAT, 42).coerceIn(30, 60),
            thSkin = p.getInt(Prefs.TH_SKIN, 42).coerceIn(30, 60),
            thLoad = p.getInt(Prefs.TH_LOAD, 85).coerceIn(50, 100),
            thRam = p.getInt(Prefs.TH_RAM, 90).coerceIn(50, 100),
            thFps = p.getInt(Prefs.TH_FPS, 80).coerceIn(40, 95),
            theme = p.getInt(Prefs.THEME, 0),
            colors = Themes.resolve(p),
            btnH = p.getInt(Prefs.BTN_H, 44).coerceIn(36, 72),
            btnR = p.getInt(Prefs.BTN_R, 10).coerceIn(0, 28),
            btnText = p.getInt(Prefs.BTN_TEXT, 14).coerceIn(12, 20),
            uiText = p.getInt(Prefs.UI_TEXT, 14).coerceIn(12, 18),
            btnFilled = p.getBoolean(Prefs.BTN_FILLED, false)
        )
    }
}
