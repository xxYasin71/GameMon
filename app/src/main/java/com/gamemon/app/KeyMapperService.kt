package com.gamemon.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/** Maps volume keys to user-defined screen coordinates using Android's accessibility gesture API. */
class KeyMapperService : AccessibilityService() {
    @Volatile private var lastForegroundPackage: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.takeIf { it.isNotBlank() }?.let { lastForegroundPackage = it }
    }
    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return false
        val prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE)
        val enabled = prefs.getBoolean("keymap_enabled", false)
        if (!enabled) return false
        val foregroundPackage = lastForegroundPackage
        if (foregroundPackage == null || GameProfiles.load(prefs).none { it.packageName == foregroundPackage }) return false
        val point = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> "fire"
            KeyEvent.KEYCODE_VOLUME_DOWN -> "aim"
            else -> return false
        }
        val x = prefs.getInt("key_${point}_x", if (point == "fire") 88 else 68).coerceIn(1, 99) / 100f
        val y = prefs.getInt("key_${point}_y", if (point == "fire") 78 else 58).coerceIn(1, 99) / 100f
        val dm = resources.displayMetrics
        val path = Path().apply { moveTo(dm.widthPixels * x, dm.heightPixels * y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 70)
        return try { dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null); true }
        catch (_: Throwable) { false }
    }
}
