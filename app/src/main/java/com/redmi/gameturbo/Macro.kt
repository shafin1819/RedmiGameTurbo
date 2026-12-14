package com.redmi.gameturbo

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

/** Non-blocking macros: every touch is injected on pointerId=9 through Shizuku, physical fingers stay untouched. */
object MacroEngine {
    private val sc = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobs = HashMap<String, Job>()

    private fun latest(id: String) = Core.profile.value.pads.firstOrNull { it.id == id }

    fun press(p: Pad) {
        val running = jobs[p.id]?.isActive == true
        when (p.mode) {
            0 -> if (!running) jobs[p.id] = sc.launch { runOnce(p.id) }
            1 -> if (!running) jobs[p.id] = sc.launch { while (isActive) runOnce(p.id) }
            else -> if (running) jobs.remove(p.id)?.cancel() else jobs[p.id] = sc.launch { while (isActive) runOnce(p.id) }
        }
    }

    fun release(p: Pad) { if (p.mode == 1) jobs.remove(p.id)?.cancel() }

    fun stopAll() { jobs.values.forEach { it.cancel() }; jobs.clear() }

    private suspend fun runOnce(id: String) {
        val p = latest(id) ?: return
        if (p.steps.isEmpty()) { delay(50); return }
        val sp = p.speed.coerceIn(0.2f, 5f)
        for (s in p.steps) {
            exec(s, sp)
            delay(max(1L, (40f / sp).toLong()))
        }
    }

    private suspend fun exec(s: Step, sp: Float) {
        val dt = SystemClock.uptimeMillis()
        Sh.touch(0, s.x1, s.y1, dt)
        if (s.type == 0) {
            try { delay(max(1L, (30f / sp).toLong())) } finally { Sh.touch(1, s.x1, s.y1, dt) }
        } else {
            try {
                val total = max(1L, (s.dur / sp).toLong())
                val n = (total / 6).coerceIn(1L, 240L).toInt()
                for (i in 1..n) {
                    delay(max(1L, total / n))
                    val f = i / n.toFloat()
                    Sh.touch(2, s.x1 + (s.x2 - s.x1) * f, s.y1 + (s.y2 - s.y1) * f, dt)
                }
            } finally {
                Sh.touch(1, s.x2, s.y2, dt)
            }
        }
    }
}
