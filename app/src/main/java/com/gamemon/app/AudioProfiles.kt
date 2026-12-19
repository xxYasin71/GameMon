package com.gamemon.app

import android.media.audiofx.Equalizer

/** Best-effort Android Equalizer wrapper. Device/ROM may reject global session 0. */
object AudioProfiles {
    private var equalizer: Equalizer? = null
    private var supported = false

    @Synchronized fun apply(preset: Int, strength: Int = 700): Boolean {
        return try {
            val eq = equalizer ?: Equalizer(0, 0).also { equalizer = it }
            if (!eq.enabled) eq.enabled = true
            val bands = eq.numberOfBands.toInt()
            if (bands <= 0) return false
            val range = eq.bandLevelRange
            val max = range[1].toInt()
            val min = range[0].toInt()
            val curves = when (preset) {
                1 -> floatArrayOf(0.8f, 0.5f, 0f, 0.4f, 0.8f) // Bass
                2 -> floatArrayOf(-0.2f, 0.2f, 0.8f, 0.4f, 0f) // Vocal
                3 -> floatArrayOf(0.5f, 0.3f, -0.2f, 0.3f, 0.7f) // Game
                else -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
            }
            for (i in 0 until bands) {
                val curve = curves[(i * curves.size / bands).coerceIn(0, curves.lastIndex)]
                val level = (curve * strength).toInt().coerceIn(min, max)
                eq.setBandLevel(i.toShort(), level.toShort())
            }
            supported = true
            true
        } catch (_: Throwable) {
            supported = false
            false
        }
    }

    fun isSupported(): Boolean = supported
    @Synchronized fun release() { try { equalizer?.release() } catch (_: Throwable) {}; equalizer = null }
}
