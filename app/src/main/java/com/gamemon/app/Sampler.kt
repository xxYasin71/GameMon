package com.gamemon.app

import android.os.SystemClock
import java.util.Locale

data class Sample(
    val fps: Float?,
    val fpsNote: String?,
    val cpuPct: Int?,
    val cpuMhz: Int?,
    val cpuTemp: Float?,
    val gpuPct: Int?,
    val gpuMhz: Int?,
    val gpuTemp: Float?,
    val skinTemp: Float?
)

/**
 * Tek bir root kabuğu çağrısıyla istenen ölçümleri toplar ve ayrıştırır.
 * Yalnızca örnekleme iş parçacığından çağrılmalı (iç durum paylaşımlı değil).
 */
class Sampler(private val scriptBody: String, private val ownPkg: String) {

    private val ws = Regex("\\s+")
    private val fgRe = Regex("ActivityRecord\\{\\S+ u\\d+ ([A-Za-z0-9_.]+)/")
    private val thermRe = Regex("mValue=(-?[0-9.]+), mType=(\\d+)")
    private val layerNameRe = Regex("^\\s*layerName\\s*[=:]\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val packageNameRe = Regex("^\\s*packageName\\s*[=:]\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val totalFramesRe = Regex("^\\s*totalFrames\\s*[=:]\\s*(\\d+)", RegexOption.IGNORE_CASE)

    private var prevTotal = 0L
    private var prevIdle = 0L

    private var zonesReady = false
    private var cpuZones: Set<String> = emptySet()
    private var gpuZones: Set<String> = emptySet()

    private var pkg = ""
    private var lastFgCheck = 0L
    private data class FrameCounter(val frames: Long, val timeMs: Long, val src: Int)
    private val previousFrames = HashMap<String, FrameCounter>()
    private var selectedFpsLayer: String? = null
    private var lastFpsValue: Float? = null
    private var lastFpsValueAt = 0L
    private var timestatsStarted = false

    /** [need]: Need bit maskesi. Hiçbir şey istenmiyorsa root'a hiç dokunulmaz. */
    fun sample(need: Int): Sample? {
        if (need == 0) return null
        val wantFps = (need and Need.FPS) != 0
        val wantCpu = (need and Need.CPU_LOAD) != 0
        val wantCpuF = (need and Need.CPU_FREQ) != 0
        val wantTemp = (need and Need.TEMP) != 0
        val wantGpu = (need and Need.GPU_LOAD) != 0
        val wantGpuF = (need and Need.GPU_FREQ) != 0

        if (wantTemp && !zonesReady) discoverZones()

        // Kapatılan bilgilerin durumu sıfırlanır: tekrar açılınca eski sayaçlarla yanlış fark hesaplanmasın.
        if (!wantCpu) {
            prevTotal = 0L
            prevIdle = 0L
        }
        if (!wantFps) {
            pkg = ""
            lastFgCheck = 0L
            resetFpsTracking()
        }

        val now = SystemClock.elapsedRealtime()
        val wantFg = wantFps && now - lastFgCheck >= 2000L
        if (wantFg) lastFgCheck = now

        val zones = if (wantTemp) (cpuZones + gpuZones).joinToString(" ") else ""
        val startTimestats = wantFps && !timestatsStarted
        val head = header(
            mode = "sample", zones = zones,
            stat = wantCpu, cpuf = wantCpuF, dt = wantTemp,
            gpu = wantGpu, gpuf = wantGpuF,
            fg = wantFg, ts = wantFps, tsStart = startTimestats
        )
        val raw = Root.exec(head + scriptBody) ?: return null
        if (startTimestats) timestatsStarted = true
        return parse(raw, wantFps)
    }

    private fun flag(b: Boolean): Int = if (b) 1 else 0

    private fun header(
        mode: String,
        zones: String,
        stat: Boolean = false,
        cpuf: Boolean = false,
        dt: Boolean = false,
        gpu: Boolean = false,
        gpuf: Boolean = false,
        fg: Boolean = false,
        ts: Boolean = false,
        tsStart: Boolean = false
    ): String =
        "MODE='$mode'\nZONES='$zones'\n" +
            "WANT_STAT=${flag(stat)}\nWANT_CPUF=${flag(cpuf)}\nWANT_DT=${flag(dt)}\n" +
            "WANT_GPU=${flag(gpu)}\nWANT_GPUF=${flag(gpuf)}\nWANT_FG=${flag(fg)}\n" +
            "WANT_TS=${flag(ts)}\nWANT_TS_START=${flag(tsStart)}\n"

    private fun discoverZones() {
        val raw = Root.exec(header(mode = "discover", zones = "") + scriptBody) ?: return
        val cpu = LinkedHashSet<String>()
        val gpu = LinkedHashSet<String>()
        for (line in raw.lineSequence()) {
            val i = line.indexOf(' ')
            if (i <= 0) continue
            val path = line.substring(0, i)
            val type = line.substring(i + 1).trim().lowercase(Locale.ROOT)
            if (type.isEmpty()) continue
            when {
                type.contains("gpu") || type.contains("g3d") || type.contains("mali") -> gpu.add(path)
                type.contains("cpu") || type.contains("soc") ||
                    type == "big" || type == "mid" || type == "little" -> cpu.add(path)
            }
        }
        cpuZones = cpu.take(24).toSet()
        gpuZones = gpu.take(8).toSet()
        zonesReady = true
    }

    private fun parse(raw: String, wantFps: Boolean): Sample {
        val sec = HashMap<String, ArrayList<String>>()
        var cur: ArrayList<String>? = null
        for (line in raw.lineSequence()) {
            if (line.startsWith("@@")) {
                val name = line.substring(2).trim()
                cur = when {
                    name == "END" -> null
                    else -> sec.getOrPut(name) { ArrayList() }
                }
            } else {
                cur?.add(line)
            }
        }

        // --- Ön plandaki uygulama
        val fgLines = sec["FG"]
        if (fgLines != null && fgLines.isNotEmpty()) {
            val ordered = fgLines.filter { it.contains("topResumedActivity") } + fgLines
            for (l in ordered) {
                val m = fgRe.find(l)
                if (m != null) {
                    pkg = m.groupValues[1]
                    break
                }
            }
        }

        // --- CPU yükü (/proc/stat farkı)
        var cpuPct: Int? = null
        val st = sec["STAT"]?.firstOrNull { it.startsWith("cpu") }
        if (st != null) {
            val t = st.trim().split(ws).drop(1).mapNotNull { it.toLongOrNull() }
            if (t.size >= 5) {
                val idle = t[3] + t[4]
                val total = t.take(8).sum()
                if (prevTotal > 0L && total > prevTotal) {
                    val dT = total - prevTotal
                    val dI = idle - prevIdle
                    cpuPct = (100L * (dT - dI) / dT).toInt().coerceIn(0, 100)
                }
                prevTotal = total
                prevIdle = idle
            }
        }

        // --- CPU frekansı (en yüksek çekirdek)
        var cpuMhz: Int? = null
        val cf = sec["CPUF"]
        if (cf != null) {
            val m = cf.mapNotNull { it.trim().toLongOrNull() }.maxOrNull()
            if (m != null && m > 0L) cpuMhz = (m / 1000L).toInt()
        }

        // --- Sıcaklıklar: önce sistemin termal servisi (HAL), yoksa termal bölgelerin ortancası.
        // Tek bir bozuk sensör değeri sonucu bozmasın diye en yüksek değil ortanca alınır.
        val cpuVals = ArrayList<Float>()
        val gpuVals = ArrayList<Float>()
        val zl = sec["ZONES"]
        if (zl != null) {
            for (l in zl) {
                val i = l.lastIndexOf(' ')
                if (i <= 0) continue
                val path = l.substring(0, i).trim()
                val t = normTemp(l.substring(i + 1)) ?: continue
                if (path in cpuZones) cpuVals.add(t)
                else if (path in gpuZones) gpuVals.add(t)
            }
        }
        var halCpu: Float? = null
        var halGpu: Float? = null
        var halSkin: Float? = null
        val dt = sec["DT"]
        if (dt != null) {
            for (l in dt) {
                val m = thermRe.find(l) ?: continue
                val v = m.groupValues[1].toFloatOrNull() ?: continue
                if (v < 15f || v > 110f) continue
                // Çıktıda önce eski "cached" değerler, en sonda anlık HAL değerleri var: sonuncu geçerli.
                when (m.groupValues[2]) {
                    "0" -> halCpu = v
                    "1" -> halGpu = v
                    "3" -> halSkin = v
                }
            }
        }
        val cpuT: Float? = halCpu ?: median(cpuVals)
        val gpuT: Float? = halGpu ?: median(gpuVals)

        // --- GPU yükü
        var gpuPct: Int? = null
        val gl = sec["GPU"]
        if (gl != null) {
            for (l in gl) {
                val i = l.indexOf(' ')
                if (i <= 0) continue
                val path = l.substring(0, i)
                val nums = l.substring(i + 1).trim().split(ws).mapNotNull { it.toLongOrNull() }
                val v: Int? = if (path.endsWith("gpubusy")) {
                    if (nums.size >= 2 && nums[1] > 0L) (nums[0] * 100L / nums[1]).toInt() else null
                } else {
                    nums.firstOrNull()?.toInt()
                }
                if (v != null) {
                    gpuPct = v.coerceIn(0, 100)
                    break
                }
            }
        }

        // --- GPU frekansı
        var gpuMhz: Int? = null
        val gf = sec["GPUF"]
        if (gf != null) {
            for (l in gf) {
                val i = l.indexOf(' ')
                if (i <= 0) continue
                val v = l.substring(i + 1).trim().split(ws).firstOrNull()?.toLongOrNull() ?: continue
                val mhz = when {
                    v >= 10_000_000L -> v / 1_000_000L // Hz
                    v >= 10_000L -> v / 1_000L         // kHz
                    else -> v                          // MHz
                }
                if (mhz > 0L) {
                    gpuMhz = mhz.toInt()
                    break
                }
            }
        }

        // --- FPS: SurfaceFlinger TimeStats toplam kare sayacının örnekler arası farkı.
        // Android 16 / HyperOS 3'te --latency yalnızca yenileme periyodu döndürebiliyor.
        // Zaman tabanı: dump'ın öncesi/sonrası /proc/uptime ortalaması (kabuk gecikmesinden bağımsız).
        // Okunamazsa elapsedRealtime'a düşülür; iki tabanı karıştırmamak için src ile işaretlenir.
        fun uptimeMs(name: String): Double? =
            sec[name]?.firstOrNull { it.isNotBlank() }?.trim()?.split(ws)?.firstOrNull()?.toDoubleOrNull()
        val t1 = uptimeMs("TT")
        val t2 = uptimeMs("TT2")
        val src = if (t1 != null && t2 != null) 1 else 0
        val nowMs = if (t1 != null && t2 != null) ((t1 + t2) / 2.0 * 1000.0).toLong()
        else SystemClock.elapsedRealtime()
        val fps = if (wantFps) fpsFromTimeStats(sec["TS"].orEmpty(), pkg, nowMs, src) else null
        val fpsNote: String? = if (!wantFps || fps != null) null else when {
            pkg.isEmpty() -> "oyun bekleniyor"
            sec["TS"].isNullOrEmpty() -> "timestats?"
            else -> "ölçülüyor"
        }

        return Sample(fps, fpsNote, cpuPct, cpuMhz, cpuT, gpuPct, gpuMhz, gpuT, halSkin)
    }

    /**
     * SurfaceFlinger TimeStats katman sayaçlarından FPS hesaplar.
     * Birden fazla SurfaceView/BLAST katmanının FPS değerlerini karşılaştırıp
     * en yükseğini seçmek hatalıdır: aynı oyuna ait yardımcı/çoğaltılmış katmanlar
     * 200-300 FPS gibi imkânsız sonuçlar üretebilir. Bu nedenle paket adına göre
     * tek bir ana oyun katmanı seçilir ve seçim örnekler arasında sabit tutulur.
     */
    private fun fpsFromTimeStats(lines: List<String>, foregroundPackage: String, nowMs: Long, src: Int): Float? {
        if (foregroundPackage.isBlank() || lines.isEmpty()) {
            resetFpsTracking()
            return null
        }

        data class LayerStats(val name: String, val packageName: String, val frames: Long)
        val parsed = ArrayList<LayerStats>()
        var name: String? = null
        var packageName = ""
        var frames: Long? = null

        fun clean(value: String): String = value.trim().trim('"', '\'')
        fun flush() {
            val n = name?.let(::clean)
            val f = frames
            if (!n.isNullOrBlank() && f != null) {
                parsed.add(LayerStats(n, clean(packageName), f))
            }
        }

        for (line in lines) {
            val nm = layerNameRe.find(line)
            if (nm != null) {
                flush()
                name = nm.groupValues[1]
                packageName = ""
                frames = null
                continue
            }
            packageNameRe.find(line)?.let {
                packageName = it.groupValues[1]
            }
            totalFramesRe.find(line)?.let {
                frames = it.groupValues[1].toLongOrNull()
            }
        }
        flush()

        val matching = parsed.filter { layer ->
            layer.packageName.equals(foregroundPackage, ignoreCase = true) ||
                (layer.packageName.isBlank() && layer.name.contains(foregroundPackage, ignoreCase = true))
        }
        if (matching.isEmpty()) {
            resetFpsTracking()
            return null
        }

        // SurfaceFlinger bazı sürümlerde aynı katmanı #id ekleyerek tekrar listeler.
        // Önce kimliksiz ana katmanı tercih ederek bu kayıtları tekilleştir.
        fun canonical(name: String) = name.replace(Regex("#\\d+$"), "").trim()
        val grouped = matching.groupBy { canonical(it.name) }
        val unique = grouped.map { (baseName, entries) ->
            entries.firstOrNull { it.name == baseName } ?: entries.maxBy { it.frames }
        }

        // Gerçek oyun görüntüsü çoğunlukla SurfaceView(BLAST)'tir. BLAST varsa
        // yardımcı katmanları kullanma; yoksa SurfaceView ana katmanına düş.
        val surfaceViews = unique.filter { it.name.contains("SurfaceView[", ignoreCase = true) }
        val blast = surfaceViews.filter { it.name.contains("BLAST", ignoreCase = true) }
        val pool = when {
            blast.isNotEmpty() -> blast
            surfaceViews.isNotEmpty() -> surfaceViews
            else -> unique
        }

        // Daha önce seçilmiş katman hâlâ varsa onu koru. İlk seçimde katman adı
        // ve BLAST önceliği kullanılır; FPS'nin yüksekliği seçim kriteri değildir.
        val selected = pool.firstOrNull { canonical(it.name) == selectedFpsLayer }
            ?: pool.sortedWith(
                compareByDescending<LayerStats> { it.name.contains("BLAST", ignoreCase = true) }
                    .thenByDescending { it.name.contains("SurfaceView[", ignoreCase = true) }
                    .thenBy { canonical(it.name) }
            ).first()

        val key = canonical(selected.name)
        if (selectedFpsLayer != key) {
            previousFrames.clear()
            selectedFpsLayer = key
            lastFpsValue = null
            lastFpsValueAt = 0L
        }

        val current = FrameCounter(selected.frames, nowMs, src)
        val previous = previousFrames[key]
        if (previous == null) {
            previousFrames[key] = current
            return null
        }
        if (previous.src != src) {
            // Zaman tabanı değişti (uptime okunamadı): örnekleri karıştırma, yeniden başla.
            previousFrames[key] = current
            lastFpsValue = null
            lastFpsValueAt = 0L
            return null
        }
        val elapsed = nowMs - previous.timeMs
        val delta = selected.frames - previous.frames
        if (elapsed <= 0L || delta < 0L) {
            previousFrames[key] = current
            lastFpsValue = null
            return null
        }

        // Bir saniyelik tek örnek yerine en az 1.8 saniyelik sayaç farkı kullan.
        // Kısa aralıklarda başlangıç sayacını güncelleme; aksi hâlde pencere büyümez.
        if (elapsed < 1800L) {
            return lastFpsValue?.takeIf { nowMs - lastFpsValueAt <= 2500L }
        }

        previousFrames[key] = current
        val value = delta * 1000f / elapsed
        // Oyunların render FPS değeri ekran yenileme hızından yüksek olabilir
        // (ör. Minecraft ve sınırsız FPS modu). Bu nedenle 120/126 Hz gibi
        // ekran tabanlı bir üst sınır uygulama. Yalnızca geçersiz sayaçları reddet.
        if (!value.isFinite() || value < 0f) {
            lastFpsValue = null
            lastFpsValueAt = 0L
            return null
        }

        lastFpsValue = value
        lastFpsValueAt = nowMs
        return value
    }

    private fun resetFpsTracking() {
        previousFrames.clear()
        selectedFpsLayer = null
        lastFpsValue = null
        lastFpsValueAt = 0L
    }

    private fun median(v: List<Float>): Float? {
        if (v.isEmpty()) return null
        val s = v.sorted()
        return s[s.size / 2]
    }

    private fun normTemp(raw: String): Float? {
        val v = raw.trim().toFloatOrNull() ?: return null
        val c = when {
            v >= 1000f -> v / 1000f
            v >= 150f -> v / 10f
            else -> v
        }
        return if (c in 15f..110f) c else null
    }
}
