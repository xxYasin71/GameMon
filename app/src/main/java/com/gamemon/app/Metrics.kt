package com.gamemon.app

/** Örnekleyicinin hangi verileri toplaması gerektiğini söyleyen bit maskesi. */
object Need {
    const val FPS = 1
    const val CPU_LOAD = 2
    const val CPU_FREQ = 4
    const val TEMP = 8
    const val GPU_LOAD = 16
    const val GPU_FREQ = 32
}

enum class Metric(
    val key: String,
    val group: Int,
    val label: String,      // gruplu/yatay görünümde satır etiketi
    val fullLabel: String,  // liste görünümündeki etiket
    val title: String,      // ayar ekranındaki ad
    val need: Int,          // root ile okunması gereken veri (0: root gerekmez)
    val defaultOn: Boolean
) {
    FPS("fps", 0, "FPS", "FPS", "FPS", Need.FPS, true),
    FRAMETIME("ft", 0, "FPS", "KARE", "Kare süresi (ms)", Need.FPS, true),
    CPU_LOAD("cpu_load", 1, "CPU", "CPU", "CPU yükü", Need.CPU_LOAD, true),
    CPU_FREQ("cpu_freq", 1, "CPU", "CPU HZ", "CPU frekansı", Need.CPU_FREQ, true),
    CPU_TEMP("cpu_temp", 1, "CPU", "CPU °C", "CPU sıcaklığı", Need.TEMP, true),
    GPU_LOAD("gpu_load", 2, "GPU", "GPU", "GPU yükü", Need.GPU_LOAD, false),
    GPU_FREQ("gpu_freq", 2, "GPU", "GPU HZ", "GPU frekansı", Need.GPU_FREQ, false),
    GPU_TEMP("gpu_temp", 2, "GPU", "GPU °C", "GPU sıcaklığı", Need.TEMP, false),
    RAM_PCT("ram_pct", 3, "RAM", "RAM", "RAM kullanımı (%)", 0, true),
    RAM_GB("ram_gb", 3, "RAM", "RAM GB", "RAM kullanımı (GB)", 0, true),
    BAT_TEMP("bat_temp", 4, "BAT", "BAT °C", "Pil sıcaklığı", 0, true),
    BAT_LEVEL("bat_level", 4, "BAT", "PİL", "Pil yüzdesi", 0, false),
    SKIN_TEMP("skin_temp", 4, "GÖVDE", "GÖVDE", "Gövde (yüzey) sıcaklığı", Need.TEMP, true)
}

object Metrics {

    /** Kayıtlı sırayı okur; bilinmeyenleri atar, eksik sayaçları sona ekler.
     * GPU sayaçları daima seçilebilir kalır; desteklenmeyen donanım verisi "--" gösterir.
     */
    fun parseOrder(s: String?): List<Metric> {
        val out = LinkedHashSet<Metric>()
        if (s != null) {
            for (k in s.split(',')) {
                val key = k.trim()
                Metric.values().firstOrNull { it.key == key }?.let { out.add(it) }
            }
        }
        for (m in Metric.values()) out.add(m)
        return out.toList()
    }

    /** Kayıt yoksa varsayılanlar; boş metin "hepsi kapalı" demektir. */
    fun parseEnabled(s: String?): Set<Metric> {
        if (s == null) return Metric.values().filter { it.defaultOn }.toSet()
        val out = LinkedHashSet<Metric>()
        for (k in s.split(',')) {
            val key = k.trim()
            Metric.values().firstOrNull { it.key == key }?.let { out.add(it) }
        }
        return out
    }
}
