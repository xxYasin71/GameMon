package com.gamemon.app

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.roundToInt

class OverlayService : Service() {

    companion object {
        @Volatile
        var running = false

        /**
         * GameMon ekranı açıkken pencere dokunuşları yutmasın (yoksa üstteki düğmeler pencerenin
         * altında kalıp çalışmaz). Pencereyi sürüklemek için başka bir uygulamadayken tut.
         */
        @Volatile
        var uiForeground = false
            private set

        @Volatile
        private var instance: OverlayService? = null

        fun onUiVisible(v: Boolean) {
            uiForeground = v
            instance?.restyle()
        }

        private const val CHANNEL = "gamemon_overlay"
        private const val NOTIF_ID = 4201
        private const val ACTION_STOP = "com.gamemon.app.STOP"
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private lateinit var lp: WindowManager.LayoutParams
    private val main = Handler(Looper.getMainLooper())
    private var view: TextView? = null
    private var worker: Thread? = null

    @Volatile
    private var alive = false

    // Ayarlar ana iş parçacığında güncellenir, örnekleme iş parçacığında okunur.
    @Volatile
    private var cfgRef: Cfg? = null
    private val cfg: Cfg get() = cfgRef!!

    @Volatile
    private var last: Readings? = null
    private var fpsPeak = 0f

    private val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    // Konum kaydı ve teşhis raporu ayar değişikliği sayılmaz.
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        val ignore = key != null && (key.startsWith("x_") || key.startsWith("y_") || key == Prefs.DIAG)
        if (!ignore) {
            cfgRef = Cfg.load(prefs)
            main.post {
                applyStyle()
                renderNow()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE)
        cfgRef = Cfg.load(prefs)
        startInForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        createOverlay()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        running = true
        instance = this
        alive = true
        startWorker()
    }

    fun restyle() {
        main.post { applyStyle() }
    }

    override fun onDestroy() {
        alive = false
        running = false
        instance = null
        worker?.interrupt()
        Root.close()
        try { GameSessions.stop(this) } catch (_: Throwable) { }
        if (::prefs.isInitialized) prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        view?.let {
            try {
                wm.removeView(it)
            } catch (_: Throwable) {
            }
        }
        view = null
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        main.post {
            val v = view ?: return@post
            loadPosition()
            if (v.isAttachedToWindow) wm.updateViewLayout(v, lp)
        }
    }

    // ---------------------------------------------------------------- bildirim

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "GameMon", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val action = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_stat),
            getString(R.string.notif_stop),
            stop
        ).build()
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .addAction(action)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    // ---------------------------------------------------------------- pencere

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun posKey(axis: String): String {
        val land = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return axis + if (land) "_l" else "_p"
    }

    private fun loadPosition() {
        val dm = resources.displayMetrics
        lp.x = prefs.getInt(posKey("x"), dp(16)).coerceIn(0, maxOf(0, dm.widthPixels - dp(120)))
        lp.y = prefs.getInt(posKey("y"), dp(64)).coerceIn(0, maxOf(0, dm.heightPixels - dp(80)))
    }

    private fun savePosition() {
        prefs.edit().putInt(posKey("x"), lp.x).putInt(posKey("y"), lp.y).apply()
    }

    private fun createOverlay() {
        val tv = TextView(this)
        tv.includeFontPadding = false
        tv.setPadding(dp(8), dp(6), dp(8), dp(6))
        tv.text = Render.boot(getString(R.string.overlay_boot), cfg)

        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            baseFlags,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        // Android 12+ alfa 0.8'in üstündeki dokunulmaz pencerelerden geçen dokunuşları engeller.
        // Kilitliyken oyuna dokunuş geçebilsin diye 0.8'in altında tutuyoruz.
        lp.alpha = 0.79f
        loadPosition()

        view = tv
        applyStyle()

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        tv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = lp.x
                    startY = lp.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (e.rawX - downX).toInt()
                    lp.y = startY + (e.rawY - downY).toInt()
                    wm.updateViewLayout(tv, lp)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    savePosition()
                    true
                }
                else -> false
            }
        }

        wm.addView(tv, lp)
    }

    private fun applyStyle() {
        val v = view ?: return
        if (!::lp.isInitialized) return
        val c = cfg
        Render.style(v, c)
        val passThrough = c.locked || uiForeground
        lp.flags = if (passThrough) baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else baseFlags
        if (v.isAttachedToWindow) wm.updateViewLayout(v, lp)
    }

    /** Ayar değişince bir sonraki ölçümü beklemeden son verilerle metni yeniden çizer. */
    private fun renderNow() {
        val r = last ?: return
        view?.text = Render.build(cfg, Root.state, r)
    }

    // ---------------------------------------------------------------- örnekleme

    private fun startWorker() {
        val script = try {
            assets.open("sample.sh").bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            ""
        }
        val pm = getSystemService(PowerManager::class.java)
        val am = getSystemService(ActivityManager::class.java)
        val sampler = Sampler(script, packageName)

        val th = Thread({
            val mi = ActivityManager.MemoryInfo()
            try {
                while (alive) {
                    val t0 = SystemClock.elapsedRealtime()
                    // Usage Access granted by the user: track play sessions and apply per-game settings.
                    try { GameSessions.tick(this) } catch (_: Throwable) { }

                    // Ekran kapalıyken ölçme, pil harcama.
                    if (!pm.isInteractive) {
                        Thread.sleep(2000)
                        continue
                    }

                    val c = cfg
                    val snap: Sample? = if (c.need != 0) {
                        try {
                            sampler.sample(c.need)
                        } catch (e: InterruptedException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                    } else {
                        null
                    }

                    am.getMemoryInfo(mi)
                    val used = mi.totalMem - mi.availMem
                    val ramPct = (used * 100f / mi.totalMem).roundToInt()
                    val ramGb = used / 1073741824f

                    var batC: Float? = null
                    var batPct: Int? = null
                    val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    if (bi != null) {
                        val t = bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                        if (t != Int.MIN_VALUE) batC = t / 10f
                        val lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                        if (lv >= 0 && sc > 0) batPct = (lv * 100f / sc).roundToInt()
                    }

                    // FPS son zamanlardaki zirvenin yüzde eşiğinin altına inerse uyarı rengi.
                    val fps = snap?.fps
                    if (fps != null) fpsPeak = maxOf(fpsPeak * 0.98f, fps) else fpsPeak = 0f
                    val warn = fps != null && (fps <= 0f || fps < fpsPeak * c.thFps / 100f)

                    val r = Readings(snap, ramPct, ramGb, batC, batPct, warn)
                    last = r
                    val text = Render.build(c, Root.state, r)
                    main.post { if (alive) view?.text = text }

                    val wait = c.intervalMs - (SystemClock.elapsedRealtime() - t0)
                    if (wait > 0) Thread.sleep(wait)
                }
            } catch (_: InterruptedException) {
            }
        }, "gamemon-sampler")
        th.isDaemon = true
        th.start()
        worker = th
    }
}
