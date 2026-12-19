package com.gamemon.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject

/** Foreground game detection is opt-in and uses Android's Usage Access permission. */
object GameSessions {
    private const val HISTORY = "game_play_history_v1"
    private var activePackage: String? = null
    private var activeSince = 0L
    private var lastEventTime = 0L
    private var lastPollAt = 0L

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    @Synchronized fun tick(context: Context) {
        if (!hasUsageAccess(context)) return
        val now = System.currentTimeMillis()
        if (now - lastPollAt < 2_000L) return
        lastPollAt = now
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val from = if (lastEventTime == 0L) maxOf(0L, now - 86_400_000L) else maxOf(now - 15_000L, lastEventTime)
        val events = manager.queryEvents(from, now)
        val event = UsageEvents.Event()
        var newestPackage: String? = null
        var newestType = -1
        var newestTime = lastEventTime
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp <= lastEventTime) continue
            val type = event.eventType
            if (type == UsageEvents.Event.MOVE_TO_FOREGROUND || type == UsageEvents.Event.ACTIVITY_RESUMED ||
                type == UsageEvents.Event.MOVE_TO_BACKGROUND || type == UsageEvents.Event.ACTIVITY_PAUSED ||
                type == UsageEvents.Event.ACTIVITY_STOPPED) {
                if (event.timeStamp >= newestTime) {
                    newestTime = event.timeStamp
                    newestPackage = event.packageName
                    newestType = type
                }
            }
        }
        if (newestTime > lastEventTime) lastEventTime = newestTime
        val foreground = when (newestType) {
            UsageEvents.Event.MOVE_TO_FOREGROUND, UsageEvents.Event.ACTIVITY_RESUMED -> newestPackage
            UsageEvents.Event.MOVE_TO_BACKGROUND, UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED ->
                if (newestPackage == activePackage) null else activePackage
            else -> activePackage
        }
        val profiles = GameProfiles.load(context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE))
        val gamePackages = profiles.map { it.packageName }.toSet()
        val next = foreground?.takeIf { it in gamePackages }
        if (next != activePackage) {
            if (activePackage != null) {
                finish(context, now)
                restoreBaseProfile(context)
            }
            activePackage = next
            activeSince = if (next != null) now else 0L
            if (next != null) applyProfile(context, next)
        }
    }

    private fun applyProfile(context: Context, pkg: String) {
        val prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        val safe = pkg.replace(Regex("[^A-Za-z0-9_.]"), "_")
        val editor = prefs.edit()
        if (!prefs.contains("gp_base_interval")) {
            editor.putInt("gp_base_interval", prefs.getInt(Prefs.INTERVAL, 1000))
            editor.putString("gp_base_metrics", prefs.getString(Prefs.ENABLED, null))
        }
        val interval = prefs.getInt("gp_${safe}_interval", 1000).coerceIn(1000, 5000)
        val enabled = prefs.getString("gp_${safe}_metrics", null)
        editor.putInt(Prefs.INTERVAL, interval)
        if (enabled != null) editor.putString(Prefs.ENABLED, enabled)
        editor.apply()
    }

    private fun restoreBaseProfile(context: Context) {
        val prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        if (!prefs.contains("gp_base_interval")) return
        val edit = prefs.edit().putInt(Prefs.INTERVAL, prefs.getInt("gp_base_interval", 1000)).remove("gp_base_interval")
        val metrics = prefs.getString("gp_base_metrics", null)
        if (metrics == null) edit.remove(Prefs.ENABLED) else edit.putString(Prefs.ENABLED, metrics)
        edit.remove("gp_base_metrics").apply()
    }

    private fun finish(context: Context, now: Long) {
        val pkg = activePackage ?: return
        val duration = (now - activeSince).coerceAtLeast(0L)
        if (duration >= 5_000L) {
            val prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
            val old = try { JSONArray(prefs.getString(HISTORY, "[]")) } catch (_: Throwable) { JSONArray() }
            val next = JSONArray()
            next.put(JSONObject().put("package", pkg).put("started", activeSince).put("duration", duration))
            for (i in 0 until minOf(old.length(), 49)) next.put(old.optJSONObject(i) ?: continue)
            prefs.edit().putString(HISTORY, next.toString()).apply()
        }
    }

    fun history(context: Context): List<JSONObject> {
        val prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        return try {
            val a = JSONArray(prefs.getString(HISTORY, "[]"))
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        } catch (_: Throwable) { emptyList() }
    }

    @Synchronized fun stop(context: Context) {
        if (activePackage != null) finish(context, System.currentTimeMillis())
        restoreBaseProfile(context)
        activePackage = null
        activeSince = 0L
        lastEventTime = 0L
        lastPollAt = 0L
    }

    fun clearHistory(context: Context) {
        context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit().remove(HISTORY).apply()
    }
}
