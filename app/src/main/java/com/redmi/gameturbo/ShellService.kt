package com.redmi.gameturbo

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.lang.reflect.Method

/** Runs inside the Shizuku shell process (app_process). */
class ShellService : IShellService.Stub() {
    private var target: Any? = null
    private var method: Method? = null

    init {
        for (cn in listOf("android.hardware.input.InputManagerGlobal", "android.hardware.input.InputManager")) {
            try {
                val c = Class.forName(cn)
                val inst = c.getMethod("getInstance").invoke(null)
                val m = c.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                target = inst
                method = m
                break
            } catch (_: Throwable) {
            }
        }
    }

    override fun destroy() {
        System.exit(0)
    }

    override fun exec(cmd: String): String = try {
        val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out
    } catch (t: Throwable) {
        ""
    }

    // Single-pointer stream on its own virtual device id, pointerId = 9 (never collides with physical 0/1).
    override fun inject(action: Int, x: Float, y: Float, downTime: Long, pointerId: Int) {
        val m = method ?: return
        val pp = MotionEvent.PointerProperties().apply { id = pointerId; toolType = MotionEvent.TOOL_TYPE_FINGER }
        val pc = MotionEvent.PointerCoords().apply { this.x = x; this.y = y; pressure = 1f; size = 1f }
        val ev = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, 1, arrayOf(pp), arrayOf(pc),
            0, 0, 1f, 1f, -1, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            m.invoke(target, ev, 0)
        } catch (_: Throwable) {
        } finally {
            ev.recycle()
        }
    }
}
