package com.gamemon.app

import android.os.SystemClock
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

private const val EOF_MARK = "\u0000__EOF__"

// Root yöneticisi onay penceresi çıkarabilir; ilk doğrulamada uzun bekle.
private const val VERIFY_TIMEOUT_MS = 20000L

private fun shQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

/** Betiği ayrı bir `sh -c` içinde çalıştırır: betikteki `exit` ana kabuğu öldürmez. */
private fun wrapScript(script: String): String = "sh -c " + shQuote(script) + " </dev/null 2>/dev/null"

/** Bilinen root yöneticileri; KernelSU Next öncelikli. */
object Managers {
    val candidates: List<Pair<String, String>> = listOf(
        "com.rifsxd.ksunext" to "KernelSU Next",
        "me.weishu.kernelsu" to "KernelSU",
        "com.sukisu.ultra" to "SukiSU Ultra",
        "me.bmax.apatch" to "APatch",
        "com.topjohnwu.magisk" to "Magisk"
    )
    const val DOWNLOAD_URL = "https://github.com/KernelSU-Next/KernelSU-Next/releases"
}

/**
 * `su` ile root komutu çalıştırır. Örnekleme için tek bir kalıcı root kabuğu açık tutulur
 * (her ölçümde yeni `su` süreci başlatmak hem yavaş hem pil yiyici).
 */
object Root {

    enum class State { UNKNOWN, GRANTED, DENIED, NO_SU }

    @Volatile
    var state: State = State.UNKNOWN
        private set

    private class Session(val proc: Process) {
        val out: OutputStream = proc.outputStream
        val lines = LinkedBlockingQueue<String>()

        @Volatile
        var dead = false

        init {
            val t = Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { r ->
                        while (true) {
                            val l = r.readLine() ?: break
                            lines.offer(l)
                        }
                    }
                } catch (_: Throwable) {
                }
                dead = true
                lines.offer(EOF_MARK)
            }, "gamemon-root-reader")
            t.isDaemon = true
            t.start()
        }

        fun kill() {
            dead = true
            try {
                out.close()
            } catch (_: Throwable) {
            }
            try {
                proc.destroy()
            } catch (_: Throwable) {
            }
        }
    }

    private val lock = Any()

    @Volatile
    private var shared: Session? = null
    private var blockedUntil = 0L
    private var failures = 0
    private var noSu = false

    private fun spawn(): Session? = try {
        noSu = false
        val pb = ProcessBuilder("su")
        pb.redirectErrorStream(true)
        Session(pb.start())
    } catch (_: IOException) {
        noSu = true
        null
    } catch (_: Throwable) {
        null
    }

    /** Komutu çalıştırıp çıktısını döndürür; zaman aşımı/kopmada null (oturumu çağıran kapatır). */
    private fun runCmd(s: Session, cmd: String, timeoutMs: Long): String? {
        val token = "__GM_" + System.nanoTime() + "__"
        try {
            s.out.write((cmd + "\necho " + token + "\n").toByteArray(Charsets.UTF_8))
            s.out.flush()
        } catch (_: IOException) {
            return null
        }
        val sb = StringBuilder()
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            val remain = deadline - SystemClock.elapsedRealtime()
            if (remain <= 0L) return null
            val line = s.lines.poll(remain, TimeUnit.MILLISECONDS) ?: return null
            if (line == EOF_MARK) return null
            val i = line.indexOf(token)
            if (i >= 0) {
                sb.append(line, 0, i)
                return sb.toString()
            }
            sb.append(line).append('\n')
        }
    }

    private fun verify(s: Session): Boolean {
        val out = runCmd(s, "id", VERIFY_TIMEOUT_MS)
        return out != null && out.contains("uid=0")
    }

    private fun open(): Session? {
        if (SystemClock.elapsedRealtime() < blockedUntil) return null
        val s = spawn()
        if (s == null || !verify(s)) {
            s?.kill()
            state = if (noSu) State.NO_SU else State.DENIED
            failures++
            blockedUntil = SystemClock.elapsedRealtime() + minOf(15000L, 3000L * failures)
            return null
        }
        failures = 0
        blockedUntil = 0L
        state = State.GRANTED
        shared = s
        return s
    }

    /** Kalıcı root kabuğunda çalıştırır. Başarısızlıkta null; sonraki çağrıda yeniden dener. */
    fun exec(script: String, timeoutMs: Long = 5000L): String? =
        synchronized(lock) { execLocked(script, timeoutMs) }

    private fun execLocked(script: String, timeoutMs: Long): String? {
        val cur = shared
        val s: Session = if (cur != null && !cur.dead) {
            cur
        } else {
            cur?.kill()
            shared = null
            open() ?: return null
        }
        val out = try {
            runCmd(s, wrapScript(script), timeoutMs)
        } catch (e: InterruptedException) {
            s.kill()
            shared = null
            throw e
        }
        if (out == null) {
            s.kill()
            shared = null
        }
        return out
    }

    /** Ayrı, tek kullanımlık root oturumu (uzun sürebilen teşhis raporu için). */
    fun execOnce(script: String, timeoutMs: Long): String? {
        val s = spawn()
        if (s == null) {
            state = if (noSu) State.NO_SU else State.DENIED
            return null
        }
        try {
            if (!verify(s)) {
                state = State.DENIED
                return null
            }
            state = State.GRANTED
            return runCmd(s, wrapScript(script), timeoutMs)
        } finally {
            s.kill()
        }
    }

    /** Kullanıcının isteğiyle root izni ister (yönetici onay penceresi çıkarabilir). Bloklar. */
    fun request(): State {
        val cur = shared
        if (cur != null && !cur.dead) {
            state = State.GRANTED
            return state
        }
        val s = spawn()
        if (s == null) {
            state = if (noSu) State.NO_SU else State.DENIED
            return state
        }
        val ok = try {
            verify(s)
        } finally {
            s.kill()
        }
        state = if (ok) State.GRANTED else State.DENIED
        if (ok) {
            failures = 0
            blockedUntil = 0L
        }
        return state
    }

    /** Kalıcı kabuğu kapatır; bloklamaz. */
    fun close() {
        val s = shared
        shared = null
        s?.kill()
    }
}
