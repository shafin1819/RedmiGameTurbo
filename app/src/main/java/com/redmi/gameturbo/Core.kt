package com.redmi.gameturbo

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Point
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.WindowManager
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Core {
    lateinit var app: Context
    val profile = MutableStateFlow(Profile())
    val inGame = MutableStateFlow(false)
    val editPad = MutableStateFlow<String?>(null)
    @Volatile var pkg: String? = null
    private val sc = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun init(c: Context) { app = c.applicationContext }

    /** Every change is auto-saved (debounced) into the active game's profile. */
    fun edit(f: (Profile) -> Profile) {
        profile.update(f)
        val p = pkg ?: return
        job?.cancel()
        job = sc.launch { delay(400); Repo.saveProfile(app, p, profile.value) }
    }

    fun toast(m: String) { Handler(Looper.getMainLooper()).post { Toast.makeText(app, m, Toast.LENGTH_SHORT).show() } }

    fun real(): Point {
        val p = Point()
        app.getSystemService(WindowManager::class.java).defaultDisplay.getRealSize(p)
        return p
    }

    fun landscape(): Pair<Int, Int> { val p = real(); return maxOf(p.x, p.y) to minOf(p.x, p.y) }
}

object Bullets { val flow = MutableSharedFlow<String>(extraBufferCapacity = 16) }

data class Tel(
    val cpuMhz: Int = 0, val gpuMhz: Int = 0, val gpuBusy: Int = 0, val temp: Float = 0f,
    val batt: Int = 0, val kbps: Int = 0, val ping: Int = 0, val fps: Int = 0, val clock: String = "--:--"
)

object Telemetry {
    val s = MutableStateFlow(Tel())
    private var started = false

    fun start(c: Context) {
        if (started) return
        started = true
        val ctx = c.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            var lb = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
            var lt = SystemClock.elapsedRealtime()
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            while (isActive) {
                var cpu = 0; var gpu = 0; var busy = 0
                if (Sh.svc != null) {
                    val o = Sh.sh(
                        "echo C:\$(cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq 2>/dev/null | sort -n | tail -1); " +
                            "echo G:\$(cat /sys/class/kgsl/kgsl-3d0/gpuclk 2>/dev/null); " +
                            "echo B:\$(cat /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage 2>/dev/null)"
                    )
                    o.lines().forEach { l ->
                        val v = l.substringAfter(':').filter { it.isDigit() }.toLongOrNull() ?: 0L
                        when {
                            l.startsWith("C:") -> cpu = (v / 1000).toInt()
                            l.startsWith("G:") -> gpu = (v / 1_000_000).toInt()
                            l.startsWith("B:") -> busy = v.toInt()
                        }
                    }
                }
                val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val temp = (b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
                val lvl = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
                val nb = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
                val nt = SystemClock.elapsedRealtime()
                val kb = if (nt > lt) ((nb - lb) * 1000L / (nt - lt) / 1024L).toInt().coerceAtLeast(0) else 0
                lb = nb; lt = nt
                s.update { it.copy(cpuMhz = cpu, gpuMhz = gpu, gpuBusy = busy, temp = temp, batt = lvl, kbps = kb, clock = fmt.format(Date())) }
                delay(1000)
            }
        }
    }
}

object FpsMeter : Choreographer.FrameCallback {
    private var running = false
    private var n = 0
    private var t0 = 0L
    private val users = HashSet<String>()

    fun need(k: String, on: Boolean) {
        if (on) users.add(k) else users.remove(k)
        if (users.isNotEmpty() && !running) {
            running = true; n = 0; t0 = 0
            Choreographer.getInstance().postFrameCallback(this)
        } else if (users.isEmpty()) running = false
    }

    override fun doFrame(ns: Long) {
        if (!running) return
        if (t0 == 0L) t0 = ns
        n++
        if (ns - t0 >= 1_000_000_000L) { Telemetry.s.update { it.copy(fps = n) }; n = 0; t0 = ns }
        Choreographer.getInstance().postFrameCallback(this)
    }
}
