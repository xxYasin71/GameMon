package com.gamemon.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.media.projection.MediaProjectionManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Collections
import java.util.Locale

class MainActivity : Activity() {

    private companion object {
        const val REQ_NOTIF = 101
        const val REQ_SCREEN_CAPTURE = 102
        val INTERVAL_LABELS = listOf("1 sn", "2 sn", "3 sn", "5 sn")
        val LAYOUT_LABELS = listOf("Gruplu", "Liste", "Yatay")
        val FONT_LABELS = listOf("Monospace", "Sans")
        val STYLE_LABELS = listOf("Çerçeveli", "Dolu")
        val COLOR_NAMES = listOf(
            "Arka plan", "Kart", "Kart çerçevesi", "Ana renk (değerler, ana düğme)",
            "Vurgu (başlık, düğme)", "Etiketler (soluk metin)", "Uyarı",
            "Yüzen pencere arka planı", "Yüzen pencere çerçevesi"
        )
        val QUICK_COLORS = listOf(
            0xFFFFFF, 0x000000, 0xFF1744, 0xFF9100, 0xFFD600,
            0x00E676, 0x00E5FF, 0x2979FF, 0xD500F9, 0xFF4081
        )
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var cfg: Cfg
    private lateinit var ui: Ui
    private var scroll: ScrollView? = null
    private var preview: TextView? = null
    private val openSections = HashSet<String>()
    private var rootBusy = false
    private var started = false
    private var toggleBtn: Button? = null
    private var lastSig = ""
    private var selectedTab = 0

    // ---------------------------------------------------------------- yaşam döngüsü

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE)
        openSections.add("info")
        rebuild()
        // Uygulama açılınca root izni iste (KernelSU Next onay penceresi çıkarabilir).
        if (savedInstanceState == null) requestRoot()
    }

    override fun onResume() {
        super.onResume()
        OverlayService.onUiVisible(true)
        // Her dönüşte ekranı baştan kurmak titreme yapıyordu: yalnızca görünen durum değiştiyse kur.
        if (started) {
            if (statusSig() != lastSig) rebuild() else refreshToggle()
        } else {
            started = true
        }
    }

    override fun onPause() {
        OverlayService.onUiVisible(false)
        super.onPause()
    }

    private fun notifOk(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun statusSig(): String =
        "${Root.state}|$rootBusy|${Settings.canDrawOverlays(this)}|${notifOk()}"

    private fun refreshToggle() {
        toggleBtn?.text = if (OverlayService.running) "Pencereyi durdur" else "Pencereyi başlat"
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        rebuild()
    }

    // ---------------------------------------------------------------- root

    private fun requestRoot() {
        if (rootBusy) return
        rootBusy = true
        rebuild()
        Thread {
            Root.request()
            runOnUiThread {
                rootBusy = false
                if (!isFinishing && !isDestroyed) rebuild()
            }
        }.start()
    }

    private fun installedManager(): String? {
        for ((pkg, name) in Managers.candidates) {
            try {
                packageManager.getPackageInfo(pkg, 0)
                return name
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun openRootManager() {
        for ((pkg, _) in Managers.candidates) {
            val i = packageManager.getLaunchIntentForPackage(pkg)
            if (i != null) {
                try {
                    startActivity(i)
                    return
                } catch (_: Throwable) {
                }
            }
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Managers.DOWNLOAD_URL)))
        } catch (_: ActivityNotFoundException) {
            toast("KernelSU Next bulunamadı ve tarayıcı açılamadı")
        }
    }

    // ---------------------------------------------------------------- arayüz kurulumu

    private fun rebuild() {
        val y = scroll?.scrollY ?: 0
        cfg = Cfg.load(prefs)
        ui = Ui(this, cfg)
        setContentView(buildRoot())
        applySystemBars()
        lastSig = statusSig()
        restoreScroll(y)
    }

    /** Kaydırma konumunu ilk çizimden önce ayarlar; yoksa ekran bir kare üstte görünüp zıplar. */
    private fun restoreScroll(y: Int) {
        val sv = scroll ?: return
        if (y <= 0) return
        sv.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                sv.viewTreeObserver.removeOnPreDrawListener(this)
                sv.scrollTo(0, y)
                return true
            }
        })
    }

    private fun applySystemBars() {
        val c = cfg.colors
        window.setBackgroundDrawable(ColorDrawable(c.bg))
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (c.isLight) mask else 0, mask)
    }

    private fun buildRoot(): View {
        val c = cfg.colors
        val root = ui.vbox()
        root.setBackgroundColor(c.bg)

        val sv = ScrollView(this)
        sv.setBackgroundColor(c.bg)
        sv.clipToPadding = false
        sv.isVerticalScrollBarEnabled = false
        scroll = sv

        val col = ui.vbox()
        sv.addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val pad = ui.dp(16)
        sv.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(b.left + pad, b.top + pad, b.right + pad, b.bottom + pad)
            WindowInsets.CONSUMED
        }

        when (selectedTab) {
            0 -> {
                col.addView(ui.text("GameMon", 32f, c.accent, true))
                col.addView(ui.text("Oyun performansı ve sistem izleme merkezi", ui.base, c.dim), ui.lp(b = 20))
                col.addView(ui.text("Gereksinimler", ui.base + 2f, c.accent, true), ui.lp(b = 8))
                val req = ui.card()
                buildRootStatus(req)
                buildOverlayStatus(req)
                buildNotifStatus(req)
                col.addView(req, ui.lp())
                val running = OverlayService.running
                val tb = ui.button(if (running) "Pencereyi durdur" else "Pencereyi başlat", primary = true) { onToggle() }
                toggleBtn = tb
                col.addView(tb, ui.lp(t = 20))
                col.addView(ui.toggle("Konumu kilitle (dokunuşlar oyuna geçsin)", cfg.locked) {
                    prefs.edit().putBoolean(Prefs.LOCKED, it).apply()
                }, ui.lp(t = 14))
                col.addView(ui.text("Canlı pencere önizlemesi", ui.base + 2f, c.accent, true), ui.lp(t = 20, b = 8))
                val box = ui.vbox()
                box.background = ui.rounded(0xFF4A4F57.toInt(), 14)
                box.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14))
                val pv = TextView(this)
                pv.includeFontPadding = false
                pv.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6))
                pv.alpha = 0.79f
                preview = pv
                stylePreview()
                box.addView(pv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                col.addView(box, ui.lp())
                col.addView(ui.dim("Önizleme örnek verilerle çizilir; gerçek ölçümler oyun üzerinde alınır."), ui.lp(t = 6))
            }
            1 -> {
                col.addView(ui.text("Oyun Merkezi", 28f, c.accent, true))
                col.addView(ui.dim("Oyun kısayolları ve mevcut canlı ölçüm motoru."), ui.lp(b = 14))
                buildGameProfiles(col)
                buildGameHistory(col)
                buildAudioCenter(col)
                buildRecordingCenter(col)
                section(col, "info", "Gösterilecek sayaçlar") { secInfo(this) }
                section(col, "window", "Oyun içi pencere görünümü") { secWindow(this) }
            }
            2 -> {
                col.addView(ui.text("Tuş Eşleme", 28f, c.accent, true))
                col.addView(ui.dim("Fiziksel tuşları ekrandaki dokunma noktalarına eşleme bölümü."), ui.lp(b = 14))
                buildKeyMapper(col)
            }
            3 -> {
                col.addView(ui.text("Kişiselleştirme", 28f, c.accent, true), ui.lp(b = 12))
                section(col, "theme", "Tema ve renkler") { secTheme(this) }
                section(col, "ui", "Arayüz ve düğmeler") { secUi(this) }
                section(col, "window", "Yüzen pencere görünümü") { secWindow(this) }
            }
            else -> {
                col.addView(ui.text("Ayarlar", 28f, c.accent, true), ui.lp(b = 12))
                section(col, "warn", "Uyarı eşikleri") { secWarn(this) }
                section(col, "diag", "Sorun giderme") { secDiag(this) }
                section(col, "reset", "Sıfırla") { secReset(this) }
                col.addView(ui.dim("GameMon • Sistem izleme ve oyun yardımcıları"), ui.lp(t = 18))
            }
        }

        root.addView(sv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val nav = ui.hbox()
        nav.setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(8))
        nav.background = ui.rounded(c.card, 16, c.stroke, 1)
        val labels = listOf("Ana Sayfa", "Oyun", "Tuşlar", "Tema", "Ayarlar")
        for (i in labels.indices) {
            val b = ui.button(labels[i], primary = selectedTab == i) {
                if (selectedTab != i) {
                    selectedTab = i
                    rebuild()
                }
            }
            b.textSize = 10f
            nav.addView(b, ui.lp(w = 0, weight = 1f, l = 2, r = 2))
        }
        root.addView(nav, ui.lp(l = 8, t = 6, r = 8, b = 8))
        return root
    }

    private fun buildGameProfiles(parent: LinearLayout) {
        val card = ui.card()
        card.addView(ui.text("Oyun profilleri", ui.base + 2f, ui.c.accent, true))
        card.addView(ui.dim("Eklediğin oyunları buradan başlatabilir ve kısayollarını yönetebilirsin."), ui.lp(t = 5))
        val profiles = GameProfiles.load(prefs).toMutableList()
        if (profiles.isEmpty()) {
            card.addView(ui.dim("Henüz oyun eklenmedi."), ui.lp(t = 10))
        } else {
            profiles.forEachIndexed { index, profile ->
                val row = ui.hbox()
                val info = ui.vbox()
                info.addView(ui.text(profile.label, ui.base, ui.c.primary, true))
                info.addView(ui.dim(profile.packageName))
                row.addView(info, ui.lp(w = 0, weight = 1f))
                row.addView(ui.iconButton("Başlat", true) { launchGameProfile(profile) }, ui.lp(l = 6))
                row.addView(ui.iconButton("Profil", false) { configureGameProfile(profile) }, ui.lp(l = 4))
                row.addView(ui.iconButton("Sil", true) {
                    profiles.removeAt(index)
                    GameProfiles.save(prefs, profiles)
                    rebuild()
                }, ui.lp(l = 4))
                card.addView(row, ui.lp(t = 10))
            }
        }
        card.addView(ui.button("+ Oyun ekle", primary = true) { addGameProfile() }, ui.lp(t = 12))
        parent.addView(card, ui.lp(b = 14))
    }

    private fun configureGameProfile(profile: GameProfile) {
        val safe = profile.packageName.replace(Regex("[^A-Za-z0-9_.]"), "_")
        val intervalKey = "gp_${safe}_interval"
        val metricsKey = "gp_${safe}_metrics"
        val current = prefs.getString(metricsKey, null)?.let { Metrics.parseEnabled(it).toMutableSet() }
            ?: Metric.values().filter { it.defaultOn }.toMutableSet()
        val labels = Metric.values().map { it.title }.toTypedArray()
        val checked = Metric.values().map { it in current }.toBooleanArray()
        val intervals = arrayOf("1 saniye", "2 saniye", "3 saniye", "5 saniye")
        val intervalValues = intArrayOf(1000, 2000, 3000, 5000)
        val selected = intervalValues.indexOf(prefs.getInt(intervalKey, 1000)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("${profile.label} profili")
            .setSingleChoiceItems(intervals, selected) { dialog, which ->
                prefs.edit().putInt(intervalKey, intervalValues[which]).apply()
            }
            .setPositiveButton("Sayaçları seç") { _, _ ->
                AlertDialog.Builder(this).setTitle("${profile.label} sayaçları")
                    .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                        if (isChecked) current.add(Metric.values()[which]) else current.remove(Metric.values()[which])
                    }
                    .setPositiveButton("Kaydet") { _, _ ->
                        prefs.edit().putString(metricsKey, current.joinToString(",") { it.key }).apply()
                        toast("Oyun profili kaydedildi. Otomatik uygulama için Kullanım erişimi gerekir.")
                    }.setNegativeButton("İptal", null).show()
            }.setNegativeButton("Kapat", null).show()
    }

    private fun buildGameHistory(parent: LinearLayout) {
        val card = ui.card()
        card.addView(ui.text("Oyun geçmişi", ui.base + 2f, ui.c.accent, true))
        if (!GameSessions.hasUsageAccess(this)) {
            card.addView(ui.dim("Oyun süresi ve otomatik profil için Kullanım erişimi izni gerekir."), ui.lp(t = 6))
            card.addView(ui.button("Kullanım erişimini aç") {
                try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Throwable) { toast("Ayarlar açılamadı") }
            }, ui.lp(t = 10))
        } else {
            val history = GameSessions.history(this)
            if (history.isEmpty()) card.addView(ui.dim("Henüz tamamlanmış oyun oturumu yok. Kayıt için GameMon yüzen penceresini açık tut."), ui.lp(t = 8))
            history.take(10).forEach { item ->
                val pkg = item.optString("package")
                val duration = item.optLong("duration") / 1000L
                val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Throwable) { pkg }
                card.addView(ui.text("$label  ·  ${duration / 60} dk ${duration % 60} sn", ui.base, ui.c.primary), ui.lp(t = 7))
            }
            card.addView(ui.button("Geçmişi temizle") { GameSessions.clearHistory(this); rebuild() }, ui.lp(t = 10))
        }
        parent.addView(card, ui.lp(b = 14))
    }

    private fun buildAudioCenter(parent: LinearLayout) {
        val card = ui.card()
        card.addView(ui.text("Ses merkezi", ui.base + 2f, ui.c.accent, true))
        card.addView(ui.dim("Android Equalizer çıkış efektini destekliyorsa uygulanır. Bazı HyperOS sürümleri global efekti engelleyebilir."), ui.lp(t = 5))
        val names = listOf("Dengeli", "Bas", "Vokal", "Oyun")
        card.addView(ui.segment(names, prefs.getInt("audio_profile", 0).coerceIn(0, 3)) { which ->
            val ok = AudioProfiles.apply(which)
            prefs.edit().putInt("audio_profile", which).apply()
            toast(if (ok) "Ses profili uygulandı" else "Cihaz global ekolayzır efektini desteklemiyor veya erişimi reddetti")
            rebuild()
        }, ui.lp(t = 10))
        parent.addView(card, ui.lp(b = 14))
    }

    private fun buildRecordingCenter(parent: LinearLayout) {
        val card = ui.card()
        card.addView(ui.text("Ekran kaydı", ui.base + 2f, ui.c.accent, true))
        card.addView(ui.dim("Kayıtlar uygulamanın Movies klasörüne MP4 olarak kaydedilir. İlk başlatmada Android ekran paylaşımı izni ister."), ui.lp(t = 5))
        val row = ui.hbox()
        row.addView(ui.button("Kaydı başlat", primary = true) { requestScreenRecording() }, ui.lp(w = 0, weight = 1f, r = 6))
        row.addView(ui.button("Kaydı durdur") { stopScreenRecording() }, ui.lp(w = 0, weight = 1f))
        card.addView(row, ui.lp(t = 10))
        val dir = getExternalFilesDir("Movies") ?: filesDir
        val recordings = dir.listFiles()?.filter { it.isFile && it.extension.equals("mp4", true) }?.sortedByDescending { it.lastModified() }.orEmpty()
        if (recordings.isEmpty()) {
            card.addView(ui.dim("Henüz kayıt dosyası yok."), ui.lp(t = 10))
        } else {
            card.addView(ui.text("Kayıt dosyaları", ui.base, ui.c.primary, true), ui.lp(t = 12))
            recordings.take(8).forEach { file ->
                val line = ui.hbox()
                val detail = ui.vbox()
                detail.addView(ui.text(file.name, ui.base - 1f, ui.c.primary))
                detail.addView(ui.dim("${file.length() / 1_048_576} MB"))
                line.addView(detail, ui.lp(w = 0, weight = 1f))
                line.addView(ui.iconButton("Sil", true) { if (file.delete()) { toast("Kayıt silindi"); rebuild() } else toast("Dosya silinemedi") })
                card.addView(line, ui.lp(t = 8))
            }
        }
        parent.addView(card, ui.lp(b = 14))
    }

    private fun requestScreenRecording() {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), REQ_SCREEN_CAPTURE)
        } catch (_: Throwable) { toast("Ekran kaydı başlatılamadı") }
    }

    private fun stopScreenRecording() {
        stopService(Intent(this, ScreenRecordingService::class.java).setAction(ScreenRecordingService.ACTION_STOP))
        toast("Kayıt durdurma isteği gönderildi")
    }

    @Deprecated("Android activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SCREEN_CAPTURE) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                val intent = Intent(this, ScreenRecordingService::class.java).apply {
                    action = ScreenRecordingService.ACTION_START
                    putExtra(ScreenRecordingService.EXTRA_RESULT, resultCode)
                    putExtra(ScreenRecordingService.EXTRA_DATA, data)
                }
                try { if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent) }
                catch (_: Throwable) { toast("Ekran kaydı servisi başlatılamadı") }
            } else toast("Ekran kaydı izni verilmedi")
        }
    }

    private fun buildKeyMapper(parent: LinearLayout) {
        val card = ui.card()
        card.addView(ui.text("Ses tuşu eşleme", ui.base + 2f, ui.c.accent, true))
        card.addView(ui.dim("Ses açma = Ateş, ses kısma = Nişan. Android Erişilebilirlik hizmeti tuşları yakalar ve tanımlı noktaya dokunma hareketi gönderir. Güç tuşu Android tarafından güvenlik nedeniyle yakalanamaz."), ui.lp(t = 6))
        val enabled = prefs.getBoolean("keymap_enabled", false)
        card.addView(ui.toggle("Tuş eşlemeyi etkinleştir", enabled) { prefs.edit().putBoolean("keymap_enabled", it).apply() }, ui.lp(t = 10))
        card.addView(ui.button("Erişilebilirlik hizmetini aç") {
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Throwable) { toast("Ayarlar açılamadı") }
        }, ui.lp(t = 8))
        card.addView(ui.text("Ateş noktası", ui.base, ui.c.primary, true), ui.lp(t = 12))
        card.addView(ui.slider({ "X: $it%" }, 1, 99, prefs.getInt("key_fire_x", 88), onChange = { v -> prefs.edit().putInt("key_fire_x", v).apply() }))
        card.addView(ui.slider({ "Y: $it%" }, 1, 99, prefs.getInt("key_fire_y", 78), onChange = { v -> prefs.edit().putInt("key_fire_y", v).apply() }))
        card.addView(ui.text("Nişan noktası", ui.base, ui.c.primary, true), ui.lp(t = 12))
        card.addView(ui.slider({ "X: $it%" }, 1, 99, prefs.getInt("key_aim_x", 68), onChange = { v -> prefs.edit().putInt("key_aim_x", v).apply() }))
        card.addView(ui.slider({ "Y: $it%" }, 1, 99, prefs.getInt("key_aim_y", 58), onChange = { v -> prefs.edit().putInt("key_aim_y", v).apply() }))
        card.addView(ui.dim("Not: Oyunlar erişilebilirlik dokunuşlarını engelleyebilir. Bazı oyunlarda ses tuşları sistem tarafından ayrıca kullanılır; gerçek cihazda test edilmelidir. Hile/anti-cheat atlatma yapılmaz."), ui.lp(t = 10))
        parent.addView(card, ui.lp())
    }

    private fun addGameProfile() {
        val c = cfg.colors
        val box = ui.vbox()
        box.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18))
        box.addView(ui.text("Oyun ekle", ui.base + 2f, c.accent, true))
        box.addView(ui.dim("Yüklü uygulamalar arasından seçebilir veya paket adını girebilirsin."), ui.lp(t = 6))
        val d = makeDialog(box)
        box.addView(ui.button("Yüklü uygulamalardan seç") {
            d.dismiss()
            chooseInstalledGame()
        }, ui.lp(t = 12))
        box.addView(ui.dim("Veya paket adını elle gir"), ui.lp(t = 12))
        val packageInput = EditText(this).apply {
            hint = "Paket adı"
            setTextColor(c.primary)
            setHintTextColor(c.dim)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
        }
        box.addView(packageInput, ui.lp(t = 10))
        box.addView(ui.button("Kontrol et ve ekle", primary = true) {
            val pkg = packageInput.text.toString().trim()
            if (pkg.isEmpty()) {
                toast("Paket adını gir")
                return@button
            }
            try {
                val app = packageManager.getApplicationInfo(pkg, 0)
                val label = packageManager.getApplicationLabel(app).toString()
                val profiles = GameProfiles.load(prefs).toMutableList()
                if (profiles.any { it.packageName == pkg }) {
                    toast("Bu oyun zaten ekli")
                } else {
                    profiles.add(GameProfile(label, pkg))
                    GameProfiles.save(prefs, profiles)
                    d.dismiss()
                    rebuild()
                    toast("$label eklendi")
                }
            } catch (_: Throwable) {
                toast("Bu paket yüklü değil veya erişilemiyor")
            }
        }, ui.lp(t = 14))
        showDialog(d)
    }

    private fun chooseInstalledGame() {
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packageManager.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                    if (pkg == packageName || label.isEmpty()) null else GameProfile(label, pkg)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
            if (apps.isEmpty()) {
                toast("Seçilebilecek uygulama bulunamadı")
                return
            }
            val labels = apps.map { "${it.label}  ·  ${it.packageName}" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Yüklü uygulamayı seç")
                .setItems(labels) { dialog, which ->
                    val chosen = apps[which]
                    val profiles = GameProfiles.load(prefs).toMutableList()
                    if (profiles.any { it.packageName == chosen.packageName }) {
                        toast("Bu uygulama zaten ekli")
                    } else {
                        profiles.add(chosen)
                        GameProfiles.save(prefs, profiles)
                        rebuild()
                        toast("${chosen.label} eklendi")
                    }
                }
                .setNegativeButton("İptal", null)
                .show()
        } catch (_: Throwable) {
            toast("Yüklü uygulamalar listelenemedi")
        }
    }

    private fun launchGameProfile(profile: GameProfile) {
        try {
            val launch = packageManager.getLaunchIntentForPackage(profile.packageName)
            if (launch == null) {
                toast("Bu uygulama başlatılamıyor")
                return
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        } catch (_: Throwable) {
            toast("Oyun başlatılamadı")
        }
    }

    private fun headerText(expanded: Boolean, title: String): String =
        (if (expanded) "▾  " else "▸  ") + title

    /** Bölüm içeriği hep kurulur; açıp kapamak yalnızca görünürlüğü değiştirir (ekranı yeniden kurmaz). */
    private fun section(parent: LinearLayout, id: String, title: String, body: LinearLayout.() -> Unit) {
        val card = ui.card()
        card.body()
        card.visibility = if (id in openSections) View.VISIBLE else View.GONE
        val header = ui.sectionHeader(title, id in openSections) {}
        header.setOnClickListener {
            val nowOpen = if (openSections.remove(id)) false else openSections.add(id)
            header.text = headerText(nowOpen, title)
            card.visibility = if (nowOpen) View.VISIBLE else View.GONE
        }
        parent.addView(header)
        parent.addView(card, ui.lp())
    }

    private fun stylePreview() {
        val pv = preview ?: return
        Render.style(pv, cfg)
        pv.text = Render.build(cfg, Root.State.GRANTED, Render.demo())
    }

    /** Yalnızca yüzen pencereyi etkileyen bir ayar değişince çağrılır (arayüzü yeniden kurmaz). */
    private fun refreshPreview() {
        cfg = Cfg.load(prefs)
        stylePreview()
    }

    // ---------------------------------------------------------------- durum satırları

    private fun statusBlock(
        parent: LinearLayout,
        msg: String,
        ok: Boolean,
        note: String?,
        buttons: List<Button>,
        topDp: Int
    ) {
        parent.addView(ui.text(msg, ui.base, if (ok) ui.c.primary else ui.c.warn), ui.lp(t = topDp))
        if (note != null) parent.addView(ui.dim(note), ui.lp(t = 4))
        if (buttons.isNotEmpty()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for ((i, b) in buttons.withIndex()) {
                row.addView(b, ui.lp(w = 0, weight = 1f, r = if (i == buttons.size - 1) 0 else 8))
            }
            parent.addView(row, ui.lp(t = 8))
        }
    }

    private fun buildRootStatus(parent: LinearLayout) {
        val st = Root.state
        val (msg, ok) = when {
            rootBusy -> "Root izni isteniyor…" to false
            st == Root.State.GRANTED -> "Root hazır" to true
            st == Root.State.DENIED -> "Root izni verilmedi" to false
            st == Root.State.NO_SU -> "Root bulunamadı (su yok)" to false
            else -> "Root durumu henüz bilinmiyor" to false
        }
        val mgr = installedManager()
        val note = when {
            rootBusy -> "KernelSU Next onay penceresi gösterirse izin ver."
            st == Root.State.GRANTED -> null
            st == Root.State.DENIED ->
                "KernelSU Next'te Süper kullanıcı listesinden GameMon'u aç, sonra “Root iste”ye bas."
            st == Root.State.NO_SU -> "KernelSU Next kurulu ve etkin olmalı."
            else -> null
        }
        val buttons = ArrayList<Button>()
        if (!rootBusy && st != Root.State.GRANTED) buttons.add(ui.button("Root iste") { requestRoot() })
        buttons.add(ui.button(if (mgr != null) "$mgr'i aç" else "KernelSU Next'i aç") { openRootManager() })
        statusBlock(parent, msg, ok, note, buttons, 0)
        if (mgr == null) {
            parent.addView(ui.dim("Root yöneticisi uygulaması bulunamadı; düğme indirme sayfasını açar."), ui.lp(t = 6))
        }
    }

    private fun buildOverlayStatus(parent: LinearLayout) {
        val ok = Settings.canDrawOverlays(this)
        val buttons = ArrayList<Button>()
        if (!ok) {
            buttons.add(
                ui.button("İzin ver") {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    )
                }
            )
        }
        statusBlock(
            parent,
            if (ok) "Diğer uygulamaların üstünde göster: tamam" else "Diğer uygulamaların üstünde göster: izin gerekli",
            ok, null, buttons, 16
        )
    }

    private fun buildNotifStatus(parent: LinearLayout) {
        val ok = notifOk()
        val buttons = ArrayList<Button>()
        if (!ok) {
            buttons.add(
                ui.button("İzin ver") {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
                    }
                }
            )
        }
        statusBlock(
            parent,
            if (ok) "Bildirim: tamam" else "Bildirim: izin gerekli (Android 13+)",
            ok, null, buttons, 16
        )
    }

    private fun onToggle() {
        val svc = Intent(this, OverlayService::class.java)
        if (OverlayService.running) {
            stopService(svc)
        } else if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        } else {
            startForegroundService(svc)
        }
        // Servisin başlaması/durması biraz sürer; yalnızca düğme yazısını güncelle.
        val sv = scroll ?: return
        sv.postDelayed({ refreshToggle() }, 500)
        sv.postDelayed({ refreshToggle() }, 1500)
    }

    // ---------------------------------------------------------------- bölümler

    private fun intPref(key: String): (Int) -> Unit = { v ->
        prefs.edit().putInt(key, v).apply()
        refreshPreview()
    }

    /** Arayüzün kendisini etkileyen ayar: sürüklerken kaydeder, bırakınca yeniden kurar. */
    private fun uiPref(key: String): (Int) -> Unit = { v -> prefs.edit().putInt(key, v).apply() }

    private fun secInfo(p: LinearLayout) {
        p.addView(
            ui.dim(
                "AÇIK/KAPALI düğmesine dokun, “Ad” ile pencerede görünen ismi değiştir, ▲▼ ile sırala. " +
                    "Kapattığın bilgi ölçülmez, pil harcamaz."
            )
        )
        val order = cfg.order
        for ((idx, m) in order.withIndex()) {
            val box = ui.vbox()
            box.background = ui.rounded(0, 10, ui.c.stroke, 1)
            box.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10))

            var on = m in cfg.enabled
            val pill = ui.pill(on)
            val top = ui.hbox()
            top.addView(pill)
            top.addView(ui.text(m.title, ui.base, ui.c.primary, true), ui.lp(w = 0, weight = 1f, l = 10))
            top.setOnClickListener {
                on = !on
                ui.stylePill(pill, on)
                setMetric(m, on)
            }
            box.addView(top)

            val bottom = ui.hbox()
            bottom.addView(ui.dim("Etiket: " + Render.labelOf(m, cfg)), ui.lp(w = 0, weight = 1f))
            bottom.addView(ui.iconButton("Ad", true) { renameMetric(m) }, ui.lp(l = 6))
            bottom.addView(ui.iconButton("▲", idx > 0) { moveMetric(idx, -1) }, ui.lp(l = 6))
            bottom.addView(ui.iconButton("▼", idx < order.size - 1) { moveMetric(idx, 1) }, ui.lp(l = 6))
            box.addView(bottom, ui.lp(t = 8))

            p.addView(box, ui.lp(t = 8))
        }
        p.addView(ui.text("Düzen", ui.base, ui.c.primary, true), ui.lp(t = 16, b = 6))
        p.addView(
            ui.segment(LAYOUT_LABELS, cfg.layout) { i ->
                prefs.edit().putInt(Prefs.LAYOUT, i).apply()
                rebuild()
            }
        )
        p.addView(
            ui.toggle("Etiketleri göster (FPS, CPU…)", cfg.labels) {
                prefs.edit().putBoolean(Prefs.LABELS, it).apply()
                refreshPreview()
            },
            ui.lp(t = 12)
        )
    }

    private fun setMetric(m: Metric, on: Boolean) {
        val set = cfg.enabled.toMutableSet()
        if (on) set.add(m) else set.remove(m)
        val s = cfg.order.filter { it in set }.joinToString(",") { it.key }
        prefs.edit().putString(Prefs.ENABLED, s).apply()
        refreshPreview()
    }

    /** Bir bilginin pencerede görünen etiketini (örn. BAT → PİL) değiştirir. */
    private fun renameMetric(m: Metric) {
        val c = cfg.colors
        val key = Prefs.NAME_PREFIX + m.key
        val box = ui.vbox()
        box.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18))
        box.addView(ui.text(m.title, ui.base + 2f, c.accent, true))
        box.addView(
            ui.dim("Pencerede bu bilginin başında görünen yazı. Boş bırakırsan varsayılan kullanılır."),
            ui.lp(t = 6)
        )
        val et = EditText(this)
        et.setText(Render.labelOf(m, cfg))
        et.setSelection(et.text.length)
        et.setTextColor(c.primary)
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, ui.base + 2f)
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        et.filters = arrayOf(InputFilter.LengthFilter(14))
        et.isSingleLine = true
        et.backgroundTintList = android.content.res.ColorStateList.valueOf(c.dim)
        box.addView(et, ui.lp(t = 12))
        box.addView(ui.dim("Varsayılan: " + (if (cfg.layout == 1) m.fullLabel else m.label)), ui.lp(t = 4))

        val d = makeDialog(box)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(ui.button("İptal") { d.dismiss() }, ui.lp(w = 0, weight = 1f, r = 6))
        row.addView(
            ui.button("Varsayılan") {
                prefs.edit().remove(key).apply()
                d.dismiss()
                rebuild()
            },
            ui.lp(w = 0, weight = 1f, r = 6)
        )
        row.addView(
            ui.button("Kaydet", primary = true) {
                val t = et.text.toString().trim()
                val e = prefs.edit()
                if (t.isEmpty()) e.remove(key) else e.putString(key, t)
                e.apply()
                d.dismiss()
                rebuild()
            },
            ui.lp(w = 0, weight = 1f)
        )
        box.addView(row, ui.lp(t = 16))
        showDialog(d)
    }

    private fun moveMetric(idx: Int, dir: Int) {
        val list = cfg.order.toMutableList()
        val j = idx + dir
        if (j !in list.indices) return
        Collections.swap(list, idx, j)
        prefs.edit().putString(Prefs.ORDER, list.joinToString(",") { it.key }).apply()
        rebuild()
    }

    private fun secWindow(p: LinearLayout) {
        p.addView(ui.slider({ "Yazı boyutu: $it sp" }, 8, 20, cfg.textSp, intPref(Prefs.TEXT_SIZE)))
        p.addView(
            ui.slider({ "Arka plan koyuluğu: %$it" }, 10, 100, cfg.opacity, intPref(Prefs.OPACITY)),
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "Köşe yuvarlaklığı: $it dp" }, 0, 24, cfg.radiusDp, intPref(Prefs.RADIUS)),
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ if (it == 0) "Çerçeve: yok" else "Çerçeve kalınlığı: $it dp" }, 0, 4, cfg.borderDp, intPref(Prefs.BORDER)),
            ui.lp(t = 14)
        )
        p.addView(ui.text("Yazı tipi", ui.base, ui.c.primary, true), ui.lp(t = 16, b = 6))
        p.addView(
            ui.segment(FONT_LABELS, cfg.font) { i ->
                prefs.edit().putInt(Prefs.FONT, i).apply()
                rebuild()
            }
        )
        p.addView(
            ui.toggle("Değerleri kalın yaz", cfg.bold) {
                prefs.edit().putBoolean(Prefs.BOLD, it).apply()
                refreshPreview()
            },
            ui.lp(t = 12)
        )
        p.addView(ui.text("Ölçüm sıklığı", ui.base, ui.c.primary, true), ui.lp(t = 16, b = 6))
        val cur = Cfg.INTERVALS.indexOf(cfg.intervalMs).let { if (it < 0) 0 else it }
        p.addView(
            ui.segment(INTERVAL_LABELS, cur) { i ->
                prefs.edit().putInt(Prefs.INTERVAL, Cfg.INTERVALS[i]).apply()
                rebuild()
            }
        )
        p.addView(ui.dim("Sık ölçüm daha fazla pil harcar. FPS en az 1,8 sn'lik pencerede hesaplanır."), ui.lp(t = 6))
    }

    private fun secWarn(p: LinearLayout) {
        p.addView(
            ui.toggle("Eşik aşılınca uyarı rengi kullan", cfg.warnOn) {
                prefs.edit().putBoolean(Prefs.WARN_ON, it).apply()
                refreshPreview()
            }
        )
        p.addView(
            ui.slider({ "CPU sıcaklığı: $it °C üstü" }, 40, 100, cfg.thTemp, intPref(Prefs.TH_TEMP)),
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "Pil sıcaklığı: $it °C üstü" }, 30, 60, cfg.thBat, intPref(Prefs.TH_BAT)),
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "Gövde sıcaklığı: $it °C üstü" }, 30, 60, cfg.thSkin, intPref(Prefs.TH_SKIN)),
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "CPU yükü: %$it üstü" }, 50, 100, cfg.thLoad, intPref(Prefs.TH_LOAD)),
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "RAM kullanımı: %$it üstü" }, 50, 100, cfg.thRam, intPref(Prefs.TH_RAM)),
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "FPS düşüşü: son zirvenin %$it altı" }, 40, 95, cfg.thFps, intPref(Prefs.TH_FPS)),
            ui.lp(t = 14)
        )
    }

    private fun secTheme(p: LinearLayout) {
        p.addView(ui.dim("Hazır bir tema seç ya da aşağıdan her rengi kendin ayarla."))
        p.addView(ui.text("Görünüm modu", ui.base, ui.c.primary, true), ui.lp(t = 12, b = 6))
        val modeLabels = listOf("Sistem", "Açık", "Koyu")
        p.addView(ui.segment(modeLabels, prefs.getInt(Prefs.THEME_MODE, 0).coerceIn(0, 2)) { mode ->
            prefs.edit().putInt(Prefs.THEME_MODE, mode).apply()
            rebuild()
        })
        val ids = Themes.presets.indices.toMutableList()
        ids.add(Themes.CUSTOM)
        for (chunk in ids.chunked(3)) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for ((k, id) in chunk.withIndex()) {
                val isCustom = id == Themes.CUSTOM
                val th = if (isCustom) Themes.custom(prefs, Themes.isDarkMode(prefs)) else Themes.presets[id]
                val selected = cfg.theme == id || (isCustom && cfg.theme !in Themes.presets.indices)
                val chip = TextView(this)
                chip.text = th.name
                chip.gravity = android.view.Gravity.CENTER
                chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, ui.base)
                chip.setTextColor(th.primary)
                chip.minHeight = ui.dp(44)
                chip.background = ui.rounded(
                    th.bg, 10,
                    if (selected) th.primary else th.stroke,
                    if (selected) 2 else 1
                )
                chip.setOnClickListener { selectTheme(id) }
                row.addView(chip, ui.lp(w = 0, weight = 1f, r = if (k == chunk.size - 1) 0 else 6))
            }
            repeat(3 - chunk.size) { row.addView(View(this), ui.lp(w = 0, weight = 1f)) }
            p.addView(row, ui.lp(t = 8))
        }
        p.addView(ui.text("Renkler", ui.base, ui.c.primary, true), ui.lp(t = 16, b = 2))
        p.addView(ui.dim("Bir renge dokunursan tema “Özel”e geçer. Renkler seçili görünüm modu için düzenlenir."))
        val cols = cfg.colors.toList()
        for ((i, name) in COLOR_NAMES.withIndex()) {
            p.addView(
                ui.colorRow(name, cols[i]) {
                    pickColor(name, cols[i]) { picked -> setCustomColor(i, picked) }
                },
                ui.lp(t = 4)
            )
        }
    }

    private fun selectTheme(id: Int) {
        val e = prefs.edit()
        if (id == Themes.CUSTOM && !Themes.hasCustom(prefs)) {
            Themes.saveCustom(e, cfg.colors.toList(), Themes.isDarkMode(prefs))
        }
        e.putInt(Prefs.THEME, id).apply()
        rebuild()
    }

    private fun setCustomColor(index: Int, color: Int) {
        val l = cfg.colors.toList().toMutableList()
        l[index] = color or Color.BLACK
        val e = prefs.edit()
        Themes.saveCustom(e, l, Themes.isDarkMode(prefs))
        e.putInt(Prefs.THEME, Themes.CUSTOM)
        e.apply()
        rebuild()
    }

    private fun secUi(p: LinearLayout) {
        p.addView(
            ui.slider({ "Düğme yüksekliği: $it dp" }, 36, 72, cfg.btnH, uiPref(Prefs.BTN_H)) { rebuild() }
        )
        p.addView(
            ui.slider({ "Düğme köşe yuvarlaklığı: $it dp" }, 0, 28, cfg.btnR, uiPref(Prefs.BTN_R)) { rebuild() },
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "Düğme yazı boyutu: $it sp" }, 12, 20, cfg.btnText, uiPref(Prefs.BTN_TEXT)) { rebuild() },
            ui.lp(t = 14)
        )
        p.addView(
            ui.slider({ "Arayüz yazı boyutu: $it sp" }, 12, 18, cfg.uiText, uiPref(Prefs.UI_TEXT)) { rebuild() },
            ui.lp(t = 14)
        )
        p.addView(ui.text("Düğme stili", ui.base, ui.c.primary, true), ui.lp(t = 16, b = 6))
        p.addView(
            ui.segment(STYLE_LABELS, if (cfg.btnFilled) 1 else 0) { i ->
                prefs.edit().putBoolean(Prefs.BTN_FILLED, i == 1).apply()
                rebuild()
            }
        )
    }

    private fun secDiag(p: LinearLayout) {
        p.addView(
            ui.dim(
                "Oyunu aç, bu düğmeye bas, oyuna dön ve 10 sn bekle. Rapor otomatik kopyalanır; " +
                    "FPS, CPU ya da sıcaklık yanlış/boş görünüyorsa bana yapıştır."
            )
        )
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(ui.button("Rapor oluştur") { startDiag() }, ui.lp(w = 0, weight = 1f, r = 8))
        row.addView(
            ui.button("Son raporu kopyala") {
                val t = prefs.getString(Prefs.DIAG, null)
                if (t == null) {
                    toast("Henüz rapor yok")
                } else {
                    copyToClipboard(t)
                    toast("Rapor kopyalandı")
                }
            },
            ui.lp(w = 0, weight = 1f)
        )
        p.addView(row, ui.lp(t = 12))
    }

    private fun secReset(p: LinearLayout) {
        p.addView(ui.dim("Tüm ayarları (tema, düzen, konum, eşikler) varsayılana döndürür."))
        p.addView(ui.button("Tüm ayarları sıfırla") { confirmReset() }, ui.lp(t = 12))
    }

    private fun confirmReset() {
        val c = cfg.colors
        val box = ui.vbox()
        box.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18))
        box.addView(ui.text("Tüm ayarlar sıfırlansın mı?", ui.base + 2f, c.accent, true))
        box.addView(ui.dim("Bu işlem geri alınamaz."), ui.lp(t = 8))
        val d = makeDialog(box)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(ui.button("Vazgeç") { d.dismiss() }, ui.lp(w = 0, weight = 1f, r = 8))
        row.addView(
            ui.button("Sıfırla", primary = true) {
                prefs.edit().clear().apply()
                d.dismiss()
                rebuild()
            },
            ui.lp(w = 0, weight = 1f)
        )
        box.addView(row, ui.lp(t = 16))
        showDialog(d)
    }

    // ---------------------------------------------------------------- teşhis

    private fun startDiag() {
        if (Root.state != Root.State.GRANTED) {
            toast("Önce root izni ver")
            return
        }
        toast("Rapor hazırlanıyor, yaklaşık 15 sn…")
        val script = try {
            assets.open("diag.sh").bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            ""
        }
        Thread {
            val out = Root.execOnce(script, 45000L) ?: "Rapor alınamadı (root yanıt vermedi)"
            prefs.edit().putString(Prefs.DIAG, out).apply()
            copyToClipboard(out)
            runOnUiThread { toast("Rapor hazır ve kopyalandı") }
        }.start()
    }

    private fun copyToClipboard(text: String) {
        try {
            val cm = getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("GameMon rapor", text))
        } catch (_: Throwable) {
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    // ---------------------------------------------------------------- diyaloglar

    private fun makeDialog(content: View): Dialog {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val sv = ScrollView(this)
        sv.addView(content)
        d.setContentView(sv)
        d.window?.setBackgroundDrawable(ui.rounded(cfg.colors.card, 16, cfg.colors.stroke, 1))
        return d
    }

    private fun showDialog(d: Dialog) {
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        d.show()
        d.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.9f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    /** RGB kaydırıcıları, HEX alanı ve hızlı renklerle renk seçici. */
    private fun pickColor(title: String, initial: Int, onPicked: (Int) -> Unit) {
        val c = cfg.colors
        var cur = initial or Color.BLACK
        var busy = false

        val box = ui.vbox()
        box.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18))
        box.addView(ui.text(title, ui.base + 2f, c.accent, true))

        val prev = View(this)
        box.addView(prev, ui.lp(h = ui.dp(48), t = 12))

        val hex = EditText(this)
        hex.setTextColor(c.primary)
        hex.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, ui.base)
        hex.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        hex.filters = arrayOf(InputFilter.LengthFilter(7))
        hex.isSingleLine = true
        hex.backgroundTintList = android.content.res.ColorStateList.valueOf(c.dim)
        box.addView(hex, ui.lp(t = 8))

        val names = arrayOf("R", "G", "B")
        val bars = Array(3) { SeekBar(this) }
        val labels = Array(3) { ui.text("", ui.base, c.primary) }

        fun refresh(updateHex: Boolean, updateBars: Boolean) {
            busy = true
            prev.background = ui.rounded(cur, 10, c.stroke, 1)
            if (updateBars) {
                bars[0].progress = Color.red(cur)
                bars[1].progress = Color.green(cur)
                bars[2].progress = Color.blue(cur)
            }
            for (i in 0..2) labels[i].text = names[i] + " " + bars[i].progress
            if (updateHex) hex.setText(String.format(Locale.US, "#%06X", cur and 0xFFFFFF))
            busy = false
        }

        for (i in 0..2) {
            val bar = bars[i]
            bar.max = 255
            bar.progressTintList = android.content.res.ColorStateList.valueOf(c.primary)
            bar.thumbTintList = android.content.res.ColorStateList.valueOf(c.primary)
            bar.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(c.stroke)
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser && !busy) {
                        cur = Color.rgb(bars[0].progress, bars[1].progress, bars[2].progress)
                        refresh(updateHex = true, updateBars = false)
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            box.addView(labels[i], ui.lp(t = 10))
            box.addView(bar)
        }

        hex.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (busy) return
                val t = s?.toString()?.trim().orEmpty()
                val h = if (t.startsWith("#")) t else "#$t"
                if (h.length == 7) {
                    try {
                        cur = Color.parseColor(h) or Color.BLACK
                        refresh(updateHex = false, updateBars = true)
                    } catch (_: IllegalArgumentException) {
                    }
                }
            }
        })

        val quick = LinearLayout(this)
        quick.orientation = LinearLayout.HORIZONTAL
        for (q in QUICK_COLORS) {
            val sw = View(this)
            val qc = q or Color.BLACK
            sw.background = ui.rounded(qc, 6, c.dim, 1)
            sw.setOnClickListener {
                cur = qc
                refresh(updateHex = true, updateBars = true)
            }
            quick.addView(sw, ui.lp(w = 0, h = ui.dp(28), weight = 1f, l = 2, r = 2))
        }
        box.addView(quick, ui.lp(t = 14))

        val d = makeDialog(box)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(ui.button("İptal") { d.dismiss() }, ui.lp(w = 0, weight = 1f, r = 8))
        row.addView(
            ui.button("Tamam", primary = true) {
                onPicked(cur)
                d.dismiss()
            },
            ui.lp(w = 0, weight = 1f)
        )
        box.addView(row, ui.lp(t = 16))

        refresh(updateHex = true, updateBars = true)
        showDialog(d)
    }
}
