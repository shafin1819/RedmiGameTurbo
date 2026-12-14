package com.redmi.gameturbo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.Equalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/** Two-tap crossfaded delay-line pitch shifter. */
class Pitch(private val ratio: Float) {
    private val n = 2048
    private val w = 640f
    private val buf = FloatArray(n)
    private var wi = 0
    private var d = 0f

    private fun read(del: Float): Float {
        var p = wi - del
        while (p < 0) p += n
        val i = p.toInt()
        val f = p - i
        return buf[i % n] * (1 - f) + buf[(i + 1) % n] * f
    }

    fun process(x: Float): Float {
        buf[wi] = x
        wi = (wi + 1) % n
        d += 1f - ratio
        if (d >= w) d -= w
        if (d < 0) d += w
        val d2 = (d + w / 2f) % w
        val g1 = 1f - abs(2f * d / w - 1f)
        return read(d + 1f) * g1 + read(d2 + 1f) * (1f - g1)
    }
}

object Features {
    private val sc = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var equ: Equalizer? = null
    private var recJob: Job? = null
    private var pingJob: Job? = null
    private var voiceJob: Job? = null
    private var bJob: Job? = null
    private var tJob: Job? = null
    private var recIdx = 0

    private val KEYS = listOf(
        "system min_refresh_rate", "system peak_refresh_rate", "system user_refresh_rate", "system miui_refresh_rate",
        "system accelerometer_rotation", "system user_rotation", "system screen_brightness", "system screen_brightness_mode",
        "system pointer_speed", "global low_power", "secure long_press_timeout", "global hide_gesture_line"
    )

    fun sh(cmd: String) { sc.launch { Sh.sh(cmd) } }

    fun snapshot(): List<String> = Sh.sh(KEYS.joinToString("; ") { "settings get $it" }).lines().map { it.trim() }

    fun restore(s: List<String>) {
        val c = StringBuilder()
        KEYS.forEachIndexed { i, k ->
            val v = s.getOrNull(i) ?: return@forEachIndexed
            c.append(if (v == "null" || v.isEmpty()) "settings delete $k; " else "settings put $k $v; ")
        }
        c.append("cmd power set-fixed-performance-mode-enabled false; cmd thermalservice reset; cmd notification set_dnd off; ")
        c.append("service call SurfaceFlinger 1015 i32 0; service call SurfaceFlinger 1022 f 1.0")
        Sh.sh(c.toString())
    }

    // Best-effort suppression of the stock HyperOS Game Turbo sidebar (keys/packages vary by build).
    fun suppressStock() = sh(
        "settings put secure gamebooster_enabled 0; settings put system game_turbo_enable 0; " +
            "am force-stop com.miui.gameturbo; am force-stop com.miui.gamebooster"
    )

    fun mode(pkg: String, m: Int) = sh(
        when (m) {
            0 -> "settings put global low_power 1; cmd power set-fixed-performance-mode-enabled false; cmd thermalservice reset; cmd game set --mode battery --user 0 $pkg"
            1 -> "settings put global low_power 0; cmd power set-fixed-performance-mode-enabled false; cmd thermalservice reset; cmd game set --mode standard --user 0 $pkg"
            2 -> "settings put global low_power 0; cmd power set-fixed-performance-mode-enabled false; cmd thermalservice reset; cmd game set --mode performance --user 0 $pkg"
            else -> "settings put global low_power 0; cmd power set-fixed-performance-mode-enabled true; cmd thermalservice override-status 0; cmd game set --mode performance --user 0 $pkg"
        }
    )

    fun brightness(v: Int) {
        bJob?.cancel()
        bJob = sc.launch {
            delay(120)
            val f = String.format(Locale.US, "%.3f", v / 100f)
            Sh.sh("settings put system screen_brightness_mode 0; settings put system screen_brightness ${(v * 2.55f).toInt()}; cmd display set-brightness $f")
        }
    }

    fun volume(ctx: Context, v: Int) {
        val am = ctx.getSystemService(AudioManager::class.java)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (v / 100f * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
    }

    fun hz(on: Boolean) = sh(
        if (on) "settings put system min_refresh_rate 120; settings put system peak_refresh_rate 120; settings put system user_refresh_rate 120; settings put system miui_refresh_rate 120"
        else "settings delete system min_refresh_rate; settings delete system peak_refresh_rate; settings delete system user_refresh_rate; settings delete system miui_refresh_rate"
    )

    fun rot(on: Boolean, rotation: Int) = sh(
        if (on) "settings put system accelerometer_rotation 0; settings put system user_rotation $rotation"
        else "settings put system accelerometer_rotation 1"
    )

    fun dnd(on: Boolean) = sh("cmd notification set_dnd ${if (on) "none" else "off"}")

    // Gesture Lock: hides the nav gesture line (system edge gestures cannot be intercepted by overlays).
    fun gesture(on: Boolean) = sh("settings put global hide_gesture_line ${if (on) 1 else 0}")

    // Hunt Vision: SurfaceFlinger contrast matrix + saturation boost (shell uid).
    fun hunt(on: Boolean) = sh(
        if (on) "service call SurfaceFlinger 1015 i32 1 f 1.3 f 0 f 0 f 0 f 0 f 1.3 f 0 f 0 f 0 f 0 f 1.3 f 0 f -0.15 f -0.15 f -0.15 f 1; service call SurfaceFlinger 1022 f 1.6"
        else "service call SurfaceFlinger 1015 i32 0; service call SurfaceFlinger 1022 f 1.0"
    )

    fun touch(p: Profile) {
        tJob?.cancel()
        tJob = sc.launch {
            delay(150)
            if (p.touchOn) Sh.sh("settings put secure long_press_timeout ${500 - p.touchResp * 40}; settings put system pointer_speed ${p.pointerSpeed}")
            else Sh.sh("settings put secure long_press_timeout 400; settings put system pointer_speed 0")
        }
    }

    // Footstep EQ: boost bands inside 2 kHz - 4 kHz on the global mix.
    fun eq(on: Boolean, gain: Int) {
        try {
            if (!on) { equ?.release(); equ = null; return }
            if (equ == null) equ = Equalizer(1000, 0).apply { enabled = true }
            val e = equ ?: return
            val r = e.bandLevelRange
            for (b in 0 until e.numberOfBands) {
                val f = e.getCenterFreq(b.toShort()) / 1000
                val lvl = if (f in 1800..4400) gain * 100 else 0
                e.setBandLevel(b.toShort(), lvl.coerceIn(r[0].toInt(), r[1].toInt()).toShort())
            }
        } catch (_: Throwable) {}
    }

    // Voice FX: live mic -> effect -> headset monitor (routing into other apps' mic needs a virtual mic device).
    fun voice(svc: GameService, mode: Int) {
        voiceJob?.cancel(); voiceJob = null
        svc.fgMic = mode > 0
        svc.promote()
        if (mode == 0) return
        voiceJob = sc.launch {
            val sr = 16000
            val min = max(AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 2048)
            var rec: AudioRecord? = null
            var trk: AudioTrack? = null
            try {
                rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min)
                trk = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(min).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build()
                rec.startRecording(); trk.play()
                val buf = ShortArray(256)
                val ps = Pitch(if (mode == 1) 0.76f else if (mode == 2) 0.92f else 1f)
                var ph = 0.0
                while (isActive) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    for (i in 0 until n) {
                        var x = buf[i] / 32768f
                        x = if (mode == 3) tanh(x * 3f) * 0.9f else ps.process(x)
                        if (mode == 2) { ph += 2 * PI * 95 / sr; x *= (0.35f + 0.65f * sin(ph).toFloat()) }
                        buf[i] = (x.coerceIn(-1f, 1f) * 32767).toInt().toShort()
                    }
                    trk.write(buf, 0, n)
                }
            } catch (_: Throwable) {
                Core.toast("VOICE FX UNAVAILABLE")
            } finally {
                try { rec?.release() } catch (_: Throwable) {}
                try { trk?.release() } catch (_: Throwable) {}
            }
        }
    }

    // Rolling 4 x 15s screenrecord buffer; long-press tile saves the last 2 segments (~30s).
    fun rec(on: Boolean) {
        recJob?.cancel(); recJob = null
        if (!on) { sh("pkill -2 screenrecord || killall -2 screenrecord"); return }
        recJob = sc.launch {
            Sh.sh("mkdir -p /data/local/tmp/gtbuf /sdcard/Movies/GameTurbo")
            while (isActive) {
                Sh.sh("screenrecord --time-limit 15 --bit-rate 8000000 /data/local/tmp/gtbuf/s${recIdx % 4}.mp4 2>&1")
                recIdx++
            }
        }
    }

    fun clip() {
        if (recJob == null) { Core.toast("START REC BUFFER FIRST"); return }
        sc.launch {
            val ts = System.currentTimeMillis()
            val a = (recIdx - 2 + 8) % 4
            val b = (recIdx - 1 + 8) % 4
            val d = "/sdcard/Movies/GameTurbo"
            Sh.sh(
                "cp /data/local/tmp/gtbuf/s$a.mp4 $d/clip_${ts}_1.mp4; cp /data/local/tmp/gtbuf/s$b.mp4 $d/clip_${ts}_2.mp4; " +
                    "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$d/clip_${ts}_1.mp4 >/dev/null 2>&1; " +
                    "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$d/clip_${ts}_2.mp4 >/dev/null 2>&1"
            )
            Core.toast("CLIP SAVED · Movies/GameTurbo")
        }
    }

    fun ping(on: Boolean) {
        pingJob?.cancel(); pingJob = null
        if (!on) { Telemetry.s.update { it.copy(ping = 0) }; return }
        pingJob = sc.launch {
            while (isActive) {
                val o = Sh.sh("ping -c 1 -W 1 8.8.8.8 2>&1")
                val ms = Regex("time=([0-9.]+)").find(o)?.groupValues?.get(1)?.toFloatOrNull()?.toInt() ?: 999
                Telemetry.s.update { it.copy(ping = ms) }
                delay(2000)
            }
        }
    }

    fun purge() { sc.launch { Sh.sh("am kill-all"); Core.toast("RAM PURGED") } }

    fun mini(ctx: Context, pkg: String) {
        sc.launch {
            val cmp = ctx.packageManager.getLaunchIntentForPackage(pkg)?.component?.flattenToShortString()
            if (cmp == null) Core.toast("NOT INSTALLED")
            else Sh.sh("settings put global enable_freeform_support 1; settings put global force_resizable_activities 1; am start --windowingMode 5 -n $cmp --user 0 || am start -n $cmp")
        }
    }

    fun stopAll() {
        eq(false, 0); rec(false); ping(false)
        voiceJob?.cancel(); voiceJob = null
        MacroEngine.stopAll()
    }
}
