package com.gamemon.app

object Prefs {
    const val NAME = "gamemon"

    // Eski anahtarlar (geriye dönük uyumlu)
    const val OPACITY = "opacity"     // 10..100 arka plan koyuluğu (%)
    const val INTERVAL = "interval"   // ms
    const val LOCKED = "locked"       // true: pencere dokunuşları oyuna geçirir

    const val DIAG = "diag"

    // Bilgiler
    const val ORDER = "metric_order"
    const val ENABLED = "metric_on"
    const val LAYOUT = "o_layout"     // 0 gruplu, 1 liste, 2 yatay
    const val LABELS = "o_labels"
    const val NAME_PREFIX = "n_"      // özel etiketler: n_<metrik anahtarı>

    // Pencere görünümü
    const val TEXT_SIZE = "o_text"
    const val RADIUS = "o_radius"
    const val BORDER = "o_border"
    const val FONT = "o_font"         // 0 monospace, 1 sans
    const val BOLD = "o_bold"

    // Uyarı eşikleri
    const val WARN_ON = "warn_on"
    const val TH_TEMP = "th_temp"
    const val TH_BAT = "th_bat"
    const val TH_SKIN = "th_skin"
    const val TH_LOAD = "th_load"
    const val TH_RAM = "th_ram"
    const val TH_FPS = "th_fps"

    // Tema
    const val THEME = "theme"         // 0..n-1 hazır tema, -1 özel
    const val THEME_MODE = "theme_mode" // 0 sistem, 1 açık, 2 koyu
    const val C_BG = "c_bg"
    const val C_CARD = "c_card"
    const val C_STROKE = "c_stroke"
    const val C_PRIMARY = "c_primary"
    const val C_ACCENT = "c_accent"
    const val C_DIM = "c_dim"
    const val C_WARN = "c_warn"
    const val C_OBG = "c_obg"
    const val C_OBD = "c_obd"

    // Uygulama arayüzü
    const val BTN_H = "ui_btn_h"
    const val BTN_R = "ui_btn_r"
    const val BTN_TEXT = "ui_btn_text"
    const val UI_TEXT = "ui_text"
    const val BTN_FILLED = "ui_btn_filled"
}
