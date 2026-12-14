package com.redmi.gameturbo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.abs

class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lr = LifecycleRegistry(this)
    private val ssc = SavedStateRegistryController.create(this)
    private val vms = ViewModelStore()

    init {
        ssc.performAttach()
        ssc.performRestore(null)
        lr.currentState = Lifecycle.State.RESUMED
    }

    override val lifecycle: Lifecycle get() = lr
    override val savedStateRegistry: SavedStateRegistry get() = ssc.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = vms
}

fun withA(col: Int, a: Float): Int = (col and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

// ---------------------------------------------------------------- Edge handle (1.5dp x 28dp glow, double inward swipe)
class EdgeHandle(c: Context, private val left: Boolean, private val onOpen: () -> Unit) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var a = 0f
    private var anim: ValueAnimator? = null
    private var hold: Runnable? = null
    private var x0 = 0f
    private var t0 = 0L
    private var lastSwipe = 0L

    private fun fade(to: Float, ms: Long) {
        anim?.cancel()
        anim = ValueAnimator.ofFloat(a, to).apply {
            duration = ms
            addUpdateListener { a = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    fun glow(ms: Long) {
        hold?.let { removeCallbacks(it) }
        fade(1f, 250)
        val r = Runnable { fade(0f, 900) }
        hold = r
        postDelayed(r, ms)
    }

    override fun onDraw(cv: Canvas) {
        if (a <= 0.01f) return
        val hh = 28 * d
        val ww = 1.5f * d
        val top = (height - hh) / 2f
        for (i in 4 downTo 1) {
            paint.color = Color.argb((55 * a / i * 2).toInt().coerceAtMost(255), 230, 0, 38)
            val l = if (left) 0f else width - ww - i * 2 * d
            val r = if (left) ww + i * 2 * d else width.toFloat()
            cv.drawRoundRect(RectF(l, top - i * d, r, top + hh + i * d), 3 * d, 3 * d, paint)
        }
        paint.color = Color.argb((255 * a).toInt(), 255, 40, 70)
        val l = if (left) 0f else width - ww
        cv.drawRoundRect(RectF(l, top, l + ww, top + hh), ww, ww, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.rawX; t0 = e.eventTime }
            MotionEvent.ACTION_UP -> {
                val dx = (e.rawX - x0) * (if (left) 1 else -1)
                if (dx > 26 * d && e.eventTime - t0 < 600) {
                    if (e.eventTime - lastSwipe < 1100) { lastSwipe = 0; onOpen() } else lastSwipe = e.eventTime
                }
            }
        }
        return true
    }
}

class CrossView(c: Context) : View(c) {
    var cfg = Cross()
    private var t = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1100; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(cv: Canvas) {
        val d = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val len = cfg.size * d
        val gap = len * 0.35f * (1f + 0.3f * t)
        for (pass in 0..1) {
            p.color = if (pass == 0) Color.argb(200, 0, 0, 0) else cfg.color
            p.strokeWidth = (if (pass == 0) 4.5f else 2.2f) * d
            cv.drawLine(cx - gap - len, cy, cx - gap, cy, p); cv.drawLine(cx + gap, cy, cx + gap + len, cy, p)
            cv.drawLine(cx, cy - gap - len, cx, cy - gap, p); cv.drawLine(cx, cy + gap, cx, cy + gap + len, p)
        }
        p.style = Paint.Style.FILL; p.color = cfg.color
        cv.drawCircle(cx, cy, 1.8f * d, p)
        p.style = Paint.Style.STROKE
    }
}

class GridView(c: Context) : View(c) {
    private val p = Paint().apply { color = Color.argb(120, 255, 255, 255); strokeWidth = 1.5f }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        for (i in 1..2) { cv.drawLine(w * i / 3, 0f, w * i / 3, h, p); cv.drawLine(0f, h * i / 3, w, h * i / 3, p) }
        cv.drawLine(w / 2 - 20, h / 2, w / 2 + 20, h / 2, p); cv.drawLine(w / 2, h / 2 - 20, w / 2, h / 2 + 20, p)
    }
}

class BulletView(c: Context) : View(c) {
    private class B(val t: String, var x: Float, val lane: Int)
    private val bs = ArrayList<B>()
    private val d = c.resources.displayMetrics.density
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 13 * d; typeface = Typeface.DEFAULT_BOLD }
    private val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 10, 0, 4) }
    private val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 230, 0, 38); strokeWidth = 2 * d }
    private var last = 0L
    private var cnt = 0

    fun push(t: String) { bs.add(B(t.take(90), width.toFloat(), cnt++ % 3)); postInvalidateOnAnimation() }

    override fun onDraw(cv: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) 16L else now - last
        last = now
        val it = bs.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.x -= 230 * d * dt / 1000f
            val w = tp.measureText(b.t)
            if (b.x + w + 24 * d < 0) { it.remove(); continue }
            val y = (b.lane * 32 + 8) * d
            cv.drawRect(b.x, y, b.x + w + 24 * d, y + 26 * d, bp)
            cv.drawLine(b.x, y, b.x, y + 26 * d, lp)
            cv.drawText(b.t, b.x + 12 * d, y + 18 * d, tp)
        }
        if (bs.isNotEmpty()) postInvalidateOnAnimation() else last = 0L
    }
}

class OrbView(c: Context, private val ov: Overlays) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var dx = 0f; private var dy = 0f; private var sx = 0f; private var sy = 0f
    private var moved = false

    override fun onDraw(cv: Canvas) {
        val r = width / 2f
        paint.shader = RadialGradient(r, r, r, intArrayOf(0xFFFF4060.toInt(), RED_INT, 0x00E60026), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(r, r, r, paint)
        paint.shader = null
        paint.color = Color.WHITE; paint.textAlign = Paint.Align.CENTER; paint.textSize = r * 0.85f; paint.typeface = Typeface.DEFAULT_BOLD
        cv.drawText("M", r, r + r * 0.3f, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val p = layoutParams as WindowManager.LayoutParams
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; sx = p.x.toFloat(); sy = p.y.toFloat(); moved = false }
            MotionEvent.ACTION_MOVE -> {
                val mx = e.rawX - dx
                val my = e.rawY - dy
                if (abs(mx) + abs(my) > 12 * resources.displayMetrics.density) moved = true
                if (moved) { p.x = (sx + mx).toInt(); p.y = (sy + my).toInt(); ov.upd("orb", p) }
            }
            MotionEvent.ACTION_UP -> if (moved) Core.edit { it.copy(orbX = p.x, orbY = p.y) } else ov.wings()
        }
        return true
    }
}

class PadView(c: Context, private val id: String) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lx = 0f
    private var ly = 0f

    private fun pad() = Core.profile.value.pads.firstOrNull { it.id == id }

    override fun onDraw(cv: Canvas) {
        val p = pad() ?: return
        val edit = Core.editPad.value != null
        val a = p.opacity / 100f
        if (a <= 0.01f && !edit) return
        val m = 8 * d
        val w = width.toFloat(); val h = height.toFloat(); val c = (w - 2 * m) * 0.22f
        val path = Path().apply {
            moveTo(m + c, m); lineTo(w - m, m); lineTo(w - m, h - m - c); lineTo(w - m - c, h - m); lineTo(m, h - m); lineTo(m, m + c); close()
        }
        paint.style = Paint.Style.STROKE
        for (i in 4 downTo 1) {
            paint.strokeWidth = i * 1.6f * d * (p.glow / 100f)
            paint.color = withA(p.color, a * 0.22f * (p.glow / 100f))
            cv.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL; paint.color = withA(0xFF141418.toInt(), a * 0.85f); cv.drawPath(path, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * d; paint.color = withA(p.color, if (a <= 0.01f) 0.35f else a); cv.drawPath(path, paint)
        paint.style = Paint.Style.FILL; paint.color = withA(Color.WHITE, if (a <= 0.01f) 0.5f else a)
        paint.textAlign = Paint.Align.CENTER; paint.textSize = 13 * d; paint.typeface = Typeface.DEFAULT_BOLD
        cv.drawText(id, w / 2, h / 2 + 5 * d, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val p = pad() ?: return false
        val editing = Core.editPad.value != null
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lx = e.rawX; ly = e.rawY; if (editing) Core.editPad.value = id else MacroEngine.press(p) }
            MotionEvent.ACTION_MOVE -> if (editing) {
                val nx = p.x + (e.rawX - lx).toInt()
                val ny = p.y + (e.rawY - ly).toInt()
                lx = e.rawX; ly = e.rawY
                Core.edit { s -> s.copy(pads = s.pads.map { if (it.id == id) it.copy(x = nx, y = ny) else it }) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!editing) MacroEngine.release(p)
        }
        return true
    }
}

/** Full-screen recorder: tap or drag anywhere to append a Tap / Drag step to the pad. */
class RecView(c: Context, private val padId: String, private val onDone: () -> Unit) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var n = 0
    private var x0 = 0f; private var y0 = 0f; private var t0 = 0L
    private var doneHit = false
    private val dots = ArrayList<PointF2>()

    private class PointF2(val x: Float, val y: Float)

    private fun doneRect() = RectF(width / 2f - 90 * d, 12 * d, width / 2f + 90 * d, 56 * d)

    override fun onDraw(cv: Canvas) {
        cv.drawColor(Color.argb(120, 0, 0, 0))
        paint.textAlign = Paint.Align.CENTER; paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = Color.WHITE; paint.textSize = 14 * d
        cv.drawText("TAP / DRAG TO RECORD STEP  ·  PAD $padId", width / 2f, height / 2f, paint)
        paint.color = RED_INT
        dots.forEach { cv.drawCircle(it.x, it.y, 8 * d, paint) }
        paint.style = Paint.Style.FILL; paint.color = RED_INT
        cv.drawRect(doneRect(), paint)
        paint.color = Color.WHITE; paint.textSize = 13 * d
        cv.drawText("DONE · $n STEPS", width / 2f, 40 * d, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { doneHit = doneRect().contains(e.x, e.y); x0 = e.rawX; y0 = e.rawY; t0 = e.eventTime }
            MotionEvent.ACTION_UP -> {
                if (doneHit) { onDone(); return true }
                val dist = abs(e.rawX - x0) + abs(e.rawY - y0)
                val st = if (dist < 24 * d) Step(0, x0, y0) else Step(1, x0, y0, e.rawX, e.rawY, (e.eventTime - t0).toInt().coerceIn(60, 1500))
                Core.edit { s -> s.copy(pads = s.pads.map { if (it.id == padId) it.copy(steps = it.steps + st) else it }) }
                n++; dots.add(PointF2(e.x, e.y)); invalidate()
            }
        }
        return true
    }
}

class LensView(c: Context) : View(c) {
    @Volatile private var bmp: Bitmap? = null
    private var sw = 0
    var zoom = 2
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = RED_INT; strokeWidth = 4f }
    private var dx = 0f; private var dy = 0f; private var sx = 0f; private var sy = 0f

    fun setFrame(b: Bitmap, srcW: Int) { bmp = b; sw = srcW; postInvalidate() }

    override fun onDraw(cv: Canvas) {
        cv.drawColor(Color.BLACK)
        val b = bmp
        if (b != null) {
            val cw = width / zoom.toFloat(); val ch = height / zoom.toFloat()
            val cx = sw / 2f; val cy = b.height / 2f
            cv.drawBitmap(b, Rect((cx - cw / 2).toInt(), (cy - ch / 2).toInt(), (cx + cw / 2).toInt(), (cy + ch / 2).toInt()), Rect(0, 0, width, height), paint)
        }
        cv.drawRect(2f, 2f, width - 2f, height - 2f, bp)
        paint.color = RED_INT; cv.drawCircle(width / 2f, height / 2f, 3f, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val p = layoutParams as WindowManager.LayoutParams
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; sx = p.x.toFloat(); sy = p.y.toFloat() }
            MotionEvent.ACTION_MOVE -> {
                p.x = (sx + e.rawX - dx).toInt(); p.y = (sy + e.rawY - dy).toInt()
                (context as? GameService)?.ov?.upd("lens", p)
            }
        }
        return true
    }
}

/** Scout lens: MediaProjection mirror, magnified around screen centre inside a FLAG_SECURE window (no feedback loop). */
class Lens(private val svc: GameService, private val ov: Overlays) {
    private var proj: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var rd: ImageReader? = null
    private var ht: HandlerThread? = null
    private var bmp: Bitmap? = null
    private var view: LensView? = null
    private var last = 0L
    val active get() = proj != null

    fun start(code: Int, data: Intent) {
        try {
            svc.fgMp = true
            svc.promote()
            val m = svc.getSystemService(MediaProjectionManager::class.java)
            val pj = m.getMediaProjection(code, data)
            proj = pj
            val pt = ov.real()
            val t = HandlerThread("gt-lens").also { it.start() }
            ht = t
            val hd = Handler(t.looper)
            pj.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { Handler(Looper.getMainLooper()).post { stop() } }
            }, hd)
            val reader = ImageReader.newInstance(pt.x, pt.y, PixelFormat.RGBA_8888, 2)
            rd = reader
            vd = pj.createVirtualDisplay("gt-lens", pt.x, pt.y, svc.resources.displayMetrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, hd)
            reader.setOnImageAvailableListener({ r ->
                val img = r.acquireLatestImage()
                if (img != null) {
                    try {
                        val now = SystemClock.uptimeMillis()
                        if (now - last >= 33) {
                            last = now
                            val pl = img.planes[0]
                            val rw = pl.rowStride / pl.pixelStride
                            var b = bmp
                            if (b == null || b.width != rw || b.height != img.height) { b = Bitmap.createBitmap(rw, img.height, Bitmap.Config.ARGB_8888); bmp = b }
                            b!!.copyPixelsFromBuffer(pl.buffer)
                            view?.setFrame(b, img.width)
                        }
                    } finally { img.close() }
                }
            }, hd)
        } catch (_: Throwable) {
            Core.toast("LENS DENIED")
            stop()
            Core.edit { it.copy(zoom = 0) }
        }
    }

    fun show(z: Int) {
        val v = (ov.get("lens") as? LensView) ?: LensView(svc).also {
            ov.add("lens", it, ov.lp(ov.dp(230f), ov.dp(140f), true).apply {
                flags = flags or WindowManager.LayoutParams.FLAG_SECURE
                x = ov.dp(24f); y = ov.dp(10f)
            })
        }
        v.zoom = z; view = v; v.invalidate()
    }

    fun stop() {
        ov.rm("lens"); view = null
        try { vd?.release() } catch (_: Throwable) {}
        try { proj?.stop() } catch (_: Throwable) {}
        try { rd?.close() } catch (_: Throwable) {}
        ht?.quitSafely()
        vd = null; proj = null; rd = null; ht = null; bmp = null
        if (svc.fgMp) { svc.fgMp = false; svc.promote() }
    }
}

// ---------------------------------------------------------------- Window manager facade
class Overlays(private val svc: GameService) {
    private val wm = svc.getSystemService(WindowManager::class.java)
    private val owner = OverlayOwner()
    private val views = HashMap<String, View>()
    private val handles = ArrayList<EdgeHandle>()
    private val main = Handler(Looper.getMainLooper())

    fun dp(v: Float) = (v * svc.resources.displayMetrics.density).toInt()
    fun real(): Point = Core.real()
    fun get(k: String): View? = views[k]
    fun has(k: String) = views.containsKey(k)

    fun lp(w: Int, h: Int, touch: Boolean, gravity: Int = Gravity.TOP or Gravity.START): WindowManager.LayoutParams {
        var f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        f = if (touch) f or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL else f or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, f, PixelFormat.TRANSLUCENT).also {
            it.gravity = gravity
            it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            it.preferredRefreshRate = 120f
            if (!touch) it.alpha = 0.8f // keeps touches flowing to the game (untrusted-overlay rule)
        }
    }

    fun add(k: String, v: View, p: WindowManager.LayoutParams) {
        rm(k)
        try { wm.addView(v, p); views[k] = v } catch (_: Throwable) {}
    }

    fun rm(k: String) { views.remove(k)?.let { try { wm.removeView(it) } catch (_: Throwable) {} } }

    fun upd(k: String, p: WindowManager.LayoutParams) { views[k]?.let { try { wm.updateViewLayout(it, p) } catch (_: Throwable) {} } }

    fun compose(k: String, p: WindowManager.LayoutParams, c: @Composable () -> Unit) {
        val v = ComposeView(svc)
        v.setViewTreeLifecycleOwner(owner)
        v.setViewTreeSavedStateRegistryOwner(owner)
        v.setViewTreeViewModelStoreOwner(owner)
        v.setContent(c)
        add(k, v, p)
    }

    fun clearAll() {
        views.keys.toList().forEach { rm(it) }
        handles.clear()
        FpsMeter.need("wing", false); FpsMeter.need("hud", false)
    }

    // -------- edge handles + startup banner
    fun showHandles() {
        handles.clear()
        val r = real()
        val y = (minOf(r.x, r.y) * 0.10f).toInt()
        listOf(true, false).forEach { left ->
            val h = EdgeHandle(svc, left) { wings() }
            val p = lp(dp(22f), dp(72f), true, Gravity.TOP or (if (left) Gravity.START else Gravity.END))
            p.y = y
            add(if (left) "hl" else "hr", h, p)
            handles.add(h)
        }
        handles.forEach { it.glow(30_000) }
    }

    fun banner() {
        val r = real()
        compose("banner", lp(-1, -1, false)) { Banner(maxOf(r.x, r.y).toFloat(), minOf(r.x, r.y).toFloat()) { rm("banner") } }
    }

    // -------- wings
    fun wings() {
        if (has("wing")) return
        FpsMeter.need("wing", true)
        val p = lp(-1, -1, true)
        p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
        compose("wing", p) { Wings(svc) { closeWings(false) } }
    }

    fun closeWings(keepEdit: Boolean) {
        rm("wing")
        FpsMeter.need("wing", false)
        if (!keepEdit) { Core.editPad.value = null; handles.forEach { it.glow(4000) } }
    }

    // -------- plugins
    fun cross(p: Profile) {
        if (!p.crossOn) { rm("cross"); return }
        val lpp = lp(dp(170f), dp(170f), false, Gravity.CENTER)
        lpp.x = dp(p.cross.dx.toFloat()); lpp.y = dp(p.cross.dy.toFloat())
        val v = (views["cross"] as? CrossView) ?: CrossView(svc).also { add("cross", it, lpp) }
        v.cfg = p.cross
        upd("cross", lpp)
        v.invalidate()
    }

    fun grid(on: Boolean) { if (!on) rm("grid") else add("grid", GridView(svc), lp(-1, -1, false)) }

    fun hangUp(on: Boolean) {
        if (!on) { rm("hang"); return }
        val g = GestureDetector(svc, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean { Core.edit { it.copy(hangUp = false) }; return true }
            override fun onDown(e: MotionEvent): Boolean = true
        })
        val v = View(svc)
        v.setBackgroundColor(Color.BLACK)
        v.setOnTouchListener { _, e -> g.onTouchEvent(e); true }
        val p = lp(-1, -1, true)
        p.flags = (p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()) or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        p.screenBrightness = 0.01f
        add("hang", v, p)
    }

    fun hud(on: Boolean) {
        FpsMeter.need("hud", on)
        if (!on) { rm("hud"); return }
        val p = lp(-2, -2, false, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        p.y = dp(6f)
        compose("hud", p) { HudPill() }
    }

    fun orb(on: Boolean) {
        if (!on) { rm("orb"); return }
        val r = real()
        val pr = Core.profile.value
        val p = lp(dp(46f), dp(46f), true)
        p.x = if (pr.orbX < 0) maxOf(r.x, r.y) - dp(70f) else pr.orbX
        p.y = pr.orbY
        add("orb", OrbView(svc, this), p)
    }

    fun bulletLane(on: Boolean) {
        if (!on) { rm("bullets"); return }
        val p = lp(-1, dp(120f), false, Gravity.TOP)
        p.y = dp(14f)
        add("bullets", BulletView(svc), p)
    }

    fun bullet(t: String) { (views["bullets"] as? BulletView)?.push(t) }

    fun syncPads(p: Profile) {
        val ids = p.pads.filter { it.on }.map { "pad_" + it.id }.toSet()
        views.keys.filter { it.startsWith("pad_") && it !in ids }.toList().forEach { rm(it) }
        p.pads.forEach { pad ->
            if (!pad.on) return@forEach
            val k = "pad_" + pad.id
            val sz = dp(pad.size.toFloat())
            val lpp = lp(sz, sz, true)
            lpp.x = pad.x; lpp.y = pad.y
            if (has(k)) { upd(k, lpp); views[k]?.invalidate() } else add(k, PadView(svc, pad.id), lpp)
        }
    }

    fun record(id: String) {
        closeWings(true)
        add("rec", RecView(svc, id) { rm("rec"); wings() }, lp(-1, -1, true))
    }

    fun thermal(t: Float, limit: Int, onAccept: () -> Unit, onIgnore: () -> Unit) {
        rm("thermal")
        val p = lp(dp(460f), -2, true, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        p.y = dp(8f)
        compose("thermal", p) { ThermalBar(t, limit, { rm("thermal"); onAccept() }, { rm("thermal"); onIgnore() }) }
        main.postDelayed({ if (has("thermal")) { rm("thermal"); onIgnore() } }, 12_000)
    }

    fun notes() {
        if (has("notes")) { rm("notes"); return }
        val p = lp(dp(270f), dp(190f), true)
        p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        p.x = dp(220f); p.y = dp(50f)
        compose("notes", p) {
            NotesWin({ rm("notes") }) { mx, my -> p.x += mx.toInt(); p.y += my.toInt(); upd("notes", p) }
        }
    }
}
