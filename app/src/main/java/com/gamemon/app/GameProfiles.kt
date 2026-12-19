package com.gamemon.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class GameProfile(val label: String, val packageName: String)

/** User-managed launch profiles. Stores only package identifiers and display names. */
object GameProfiles {
    private const val KEY = "game_profiles_v1"

    fun load(prefs: SharedPreferences): List<GameProfile> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val label = item.optString("label").trim()
                    val pkg = item.optString("package").trim()
                    if (label.isNotEmpty() && pkg.isNotEmpty() && none { it.packageName == pkg }) {
                        add(GameProfile(label, pkg))
                    }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun save(prefs: SharedPreferences, profiles: List<GameProfile>) {
        val array = JSONArray()
        profiles.distinctBy { it.packageName }.forEach { profile ->
            array.put(JSONObject().put("label", profile.label).put("package", profile.packageName))
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }
}
