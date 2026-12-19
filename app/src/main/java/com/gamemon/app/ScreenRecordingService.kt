package com.gamemon.app

import android.app.*
import android.content.pm.ServiceInfo
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.File

class ScreenRecordingService : Service() {
    companion object {
        const val ACTION_START = "com.gamemon.app.RECORD_START"
        const val ACTION_STOP = "com.gamemon.app.RECORD_STOP"
        const val EXTRA_RESULT = "result_code"
        const val EXTRA_DATA = "result_data"
        private const val CHANNEL = "gamemon_recording"
        private const val NOTIFICATION_ID = 4202
    }
    private var projection: MediaProjection? = null
    private var recorder: MediaRecorder? = null
    private var display: VirtualDisplay? = null
    private var output: File? = null
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() { stopRecording(); stopSelf() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopRecording(); stopSelf(); return START_NOT_STICKY }
        if (intent?.action == ACTION_START) {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            else startForeground(NOTIFICATION_ID, notification())
            startRecording(intent)
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Ekran kaydı", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 2, Intent(this, ScreenRecordingService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle("GameMon ekran kaydı").setContentText("Kayıt devam ediyor").addAction(Notification.Action.Builder(null, "Durdur", stop).build()).build()
    }

    private fun startRecording(intent: Intent) {
        try {
            val code = intent.getIntExtra(EXTRA_RESULT, Activity.RESULT_CANCELED)
            @Suppress("DEPRECATION")
            val data = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java) else intent.getParcelableExtra(EXTRA_DATA)
            if (code != Activity.RESULT_OK || data == null) { stopSelf(); return }
            val pm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = pm.getMediaProjection(code, data)
            projection?.registerCallback(projectionCallback, android.os.Handler(mainLooper))
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val width = (metrics.widthPixels / 2) * 2
            val height = (metrics.heightPixels / 2) * 2
            val rate = metrics.densityDpi
            val dir = getExternalFilesDir("Movies") ?: filesDir
            output = File(dir, "GameMon-${System.currentTimeMillis()}.mp4")
            @Suppress("DEPRECATION")
            val mr = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            recorder = mr
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            mr.setVideoEncodingBitRate(8_000_000)
            mr.setVideoFrameRate(30)
            mr.setVideoSize(width, height)
            mr.setOutputFile(output!!.absolutePath)
            mr.prepare()
            display = projection!!.createVirtualDisplay("GameMonRecording", width, height, rate, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, mr.surface, null, null)
            mr.start()
        } catch (_: Throwable) {
            stopRecording(); stopSelf()
        }
    }

    private fun stopRecording() {
        try { recorder?.stop() } catch (_: Throwable) {}
        try { display?.release() } catch (_: Throwable) {}
        try { recorder?.reset(); recorder?.release() } catch (_: Throwable) {}
        try { projection?.stop() } catch (_: Throwable) {}
        recorder = null; display = null; projection = null
    }

    override fun onDestroy() { stopRecording(); super.onDestroy() }
}
