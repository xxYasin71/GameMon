package com.gamemon.app

import android.content.SharedPreferences
import android.graphics.Color
import android.content.res.Configuration
import android.content.res.Resources

class Colors(
    val name: String,
    val bg: Int,
    val card: Int,
    val stroke: Int,
    val primary: Int,   // değerler, ana düğme
    val accent: Int,    // başlıklar, ikincil düğmeler
    val dim: Int,       // etiketler, soluk metin
    val warn: Int,      // uyarı
    val oBg: Int,       // yüzen pencere arka planı
    val oBorder: Int    // yüzen pencere çerçevesi
) {
    val isLight: Boolean = lum(bg) > 0.5f

    fun toList(): List<Int> = listOf(bg, card, stroke, primary, accent, dim, warn, oBg, oBorder)

    /** Aynı temanın açık görünümü; vurgu renkleri korunur, yüzey ve metin tonları uyarlanır. */
    fun lightVariant(): Colors = Colors(
        name, hColor(0xFFF4F6FA), hColor(0xFFFFFFFF), hColor(0xFFD9E0E8),
        primary, accent, hColor(0xFF586575), warn, hColor(0xFFF8FAFC), hColor(0xFFB8C5D3)
    )

    /** Açık preset seçildiğinde koyu modu için dengeli yüzeyler üretir. */
    fun darkVariant(): Colors = Colors(
        name, hColor(0xFF101318), hColor(0xFF1B2028), hColor(0xFF343C48),
        primary, accent, hColor(0xFFAAB4C2), warn, hColor(0xFF101318), hColor(0xFF526071)
    )

    private fun hColor(value: Long): Int = (value or 0xFF000000).toInt()

    companion object {
        fun lum(c: Int): Float =
            (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

        /** Verilen zemin üstünde okunur metin rengi. */
        fun on(bg: Int): Int = if (lum(bg) > 0.55f) Color.BLACK else Color.WHITE

        fun fromList(name: String, l: List<Int>): Colors =
            Colors(name, l[0], l[1], l[2], l[3], l[4], l[5], l[6], l[7], l[8])
    }
}

object Themes {
    const val CUSTOM = -1

    private fun h(v: Long): Int = (0xFF000000 or v).toInt()

    val presets: List<Colors> = listOf(
        Colors("Matrix", h(0x000000), h(0x0C120D), h(0x1D3A27), h(0x00E676), h(0xFFD600), h(0x5FA777), h(0xFFD600), h(0x000000), h(0x0A6B3A)),
        Colors("Siber", h(0x0A0014), h(0x140A24), h(0x3A1E5C), h(0x00F0FF), h(0xFF2ED1), h(0x8A6FBF), h(0xFFEA00), h(0x05000D), h(0x1B7F8C)),
        Colors("Okyanus", h(0x04121C), h(0x08202F), h(0x123A52), h(0x4FC3F7), h(0xFFCA28), h(0x6A9BB5), h(0xFF7043), h(0x020B12), h(0x24607F)),
        Colors("Kehribar", h(0x0D0800), h(0x1A1208), h(0x3D2B0F), h(0xFFB300), h(0xFFE082), h(0xA68A4E), h(0xFF5252), h(0x080500), h(0x8A6200)),
        Colors("Kızıl", h(0x0A0000), h(0x160808), h(0x3D1414), h(0xFF5252), h(0xFF8A80), h(0xB07070), h(0xFFEB3B), h(0x080000), h(0x8A2A2A)),
        Colors("Mor", h(0x0B0614), h(0x150D22), h(0x33214D), h(0xB388FF), h(0xEA80FC), h(0x8D7BB0), h(0xFFD740), h(0x07030E), h(0x5E3FA0)),
        Colors("Mono", h(0x000000), h(0x111111), h(0x333333), h(0xFFFFFF), h(0xBDBDBD), h(0x9E9E9E), h(0xFFD600), h(0x000000), h(0x555555)),
        Colors("Gündüz", h(0xF4F7FA), h(0xFFFFFF), h(0xD0D7DE), h(0x00796B), h(0x0277BD), h(0x5F6B76), h(0xE65100), h(0xFFFFFF), h(0x90A4AE)),
        // Yeni temalar — mevcut sekiz tema ve kayıtlı indeksler korunur.
        Colors("Android Classic", h(0x101418), h(0x1B2229), h(0x34434F), h(0x8AB4F8), h(0xA8C7FA), h(0xAAB7C4), h(0xF9AB00), h(0x101418), h(0x527DAA)),
        Colors("HyperOS", h(0x101116), h(0x1C1B22), h(0x393640), h(0xFF6B35), h(0xFF9671), h(0xB8B5C0), h(0xFFCA28), h(0x101116), h(0xA94F32)),
        Colors("Samsung One UI", h(0x10131A), h(0x1B202B), h(0x343D4D), h(0x7C9DFF), h(0xA8BBFF), h(0xAAB4C7), h(0xFFB86B), h(0x10131A), h(0x536EBC)),
        Colors("iOS", h(0x111318), h(0x1D2028), h(0x383D49), h(0x0A84FF), h(0x64B5FF), h(0xA5A9B3), h(0xFF9F0A), h(0x111318), h(0x246EB5)),
        Colors("Nothing OS", h(0x080808), h(0x171717), h(0x3A3A3A), h(0xF2F2F2), h(0xE53935), h(0xA0A0A0), h(0xFF5252), h(0x080808), h(0x777777)),
        Colors("Glass Gaming", h(0x101A2B), h(0x26364A), h(0x58718C), h(0x67E8F9), h(0xA5F3FC), h(0xA6B8CC), h(0xFBBF24), h(0x101A2B), h(0x4B9AB0)),
        Colors("Nord", h(0x2E3440), h(0x3B4252), h(0x4C566A), h(0x88C0D0), h(0x8FBCBB), h(0xD8DEE9), h(0xEBCB8B), h(0x2E3440), h(0x5E819D)),
        Colors("Cyberpunk", h(0x100A1F), h(0x1D1233), h(0x49245F), h(0x00F5D4), h(0xF15BB5), h(0xB99BCB), h(0xFEE440), h(0x100A1F), h(0x8B3D9C))
    )

    private val customKeys = arrayOf(
        Prefs.C_BG, Prefs.C_CARD, Prefs.C_STROKE, Prefs.C_PRIMARY, Prefs.C_ACCENT,
        Prefs.C_DIM, Prefs.C_WARN, Prefs.C_OBG, Prefs.C_OBD
    )
    private val customLightKeys = arrayOf(
        "c_light_bg", "c_light_card", "c_light_stroke", "c_light_primary", "c_light_accent",
        "c_light_dim", "c_light_warn", "c_light_obg", "c_light_obd"
    )

    fun isDarkMode(p: SharedPreferences): Boolean {
        return when (p.getInt(Prefs.THEME_MODE, 0).coerceIn(0, 2)) {
            1 -> false
            2 -> true
            else -> (Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
    }

    /** Koyu özel palet; eski sürümlerin kayıtlı renk anahtarları korunur. */
    fun custom(p: SharedPreferences): Colors = custom(p, true)

    fun custom(p: SharedPreferences, dark: Boolean): Colors {
        val keys = if (dark) customKeys else customLightKeys
        val darkDefaults = presets[0].toList()
        val defaults = if (dark) darkDefaults else presets[0].lightVariant().toList()
        val l = keys.indices.map { p.getInt(keys[it], defaults[it]) }
        return Colors.fromList("Özel", l)
    }

    fun hasCustom(p: SharedPreferences): Boolean = p.contains(Prefs.C_BG) || p.contains(customLightKeys[0])

    fun resolve(p: SharedPreferences): Colors {
        val dark = isDarkMode(p)
        val idx = p.getInt(Prefs.THEME, 0)
        if (idx !in presets.indices) return custom(p, dark)
        val base = presets[idx]
        return if (dark) {
            if (base.isLight) base.darkVariant() else base
        } else {
            if (base.isLight) base else base.lightVariant()
        }
    }

    fun saveCustom(e: SharedPreferences.Editor, l: List<Int>, dark: Boolean = true) {
        val keys = if (dark) customKeys else customLightKeys
        for (i in keys.indices) e.putInt(keys[i], l[i] or Color.BLACK)
    }
}
