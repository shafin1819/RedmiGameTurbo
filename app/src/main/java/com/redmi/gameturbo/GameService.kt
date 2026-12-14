package com.redmi.gameturbo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameService : Service() {
    companion object {
        @Volatile var inst: GameService? = null
        val KEEP = setOf("com.android.chrome", "com.whatsapp", "com.discord", "com.android.systemui")
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var ov: Overlays
    lateinit var lens: Lens
    @Volatile var fgMp = false
    @Volatile var fgMic = false
    private var game: String? = null
    private var fg: String? = null
    private var prev: Profile? = null
    private var snap: List<String> = emptyList()
    private var games: List<Game> = emptyList()
    private var thermalJob: Job? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        inst = this
        Core.init(this)
        Telemetry.start(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("gt", "Game Turbo 4 Pro", NotificationManager.IMPORTANCE_MIN))
        promote()
        ov = Overlays(this)
        lens = Lens(this, ov)
        Sh.bind(this)
        scope.launch { games = Repo.games(this@GameService); detect() }
        scope.launch {
            Core.profile.collect { p ->
                if (game != null && p != prev) { val o = prev; prev = p; onProfile(o, p) }
            }
        }
        scope.launch { Core.editPad.collect { if (game != null) ov.syncPads(Core.profile.value) } }
        scope.launch { Bullets.flow.collect { ov.bullet(it) } }
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Sh.bind(this)
        scope.launch {
            games = Repo.games(this@GameService)
            i?.getStringExtra("pkg")?.let { if (game != it) { if (game != null) exit(); enter(it) } }
        }
        return START_STICKY
    }

    override fun onDestroy() { if (game != null) exit(); inst = null; super.onDestroy() }

    private fun note(): Notification = Notification.Builder(this, "gt")
        .setSmallIcon(R.drawable.redmi_logo).setContentTitle("REDMI GAME TURBO 4 PRO")
        .setContentText("RAGE ENGINE STANDBY").setOngoing(true).build()

    fun promote() {
        var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        if (fgMp) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (fgMic) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        try {
            ServiceCompat.startForeground(this, 1, note(), t)
        } catch (_: Throwable) {
            if (fgMic) { fgMic = false; Core.toast("MIC BLOCKED") }
        }
    }

    // ---------------------------------------------------------- auto game detection
    private suspend fun detect() {
        val usm = getSystemService(UsageStatsManager::class.java)
        var from = System.currentTimeMillis() - 300_000
        var n = 0
        while (scope.isActive) {
            try {
                val now = System.currentTimeMillis()
                val ev = usm.queryEvents(from, now)
                val e = UsageEvents.Event()
                var top: String? = null
                while (ev.hasNextEvent()) { ev.getNextEvent(e); if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) top = e.packageName }
                from = now - 1000
                if (top != null && top != fg) { fg = top; onFg(top) }
                if (++n % 15 == 0) games = Repo.games(this)
            } catch (_: Throwable) {}
            delay(900)
        }
    }

    private fun onFg(pkg: String) {
        val g = game
        val isGame = games.any { it.pkg == pkg }
        if (g == null) { if (isGame) enter(pkg) }
        else if (pkg != g && pkg != packageName && pkg !in KEEP) { exit(); if (isGame) enter(pkg) }
    }

    private fun enter(pkg: String) {
        scope.launch {
            game = pkg; Core.pkg = pkg
            val (w, h) = Core.landscape()
            val saved = Repo.profile(this@GameService, pkg)
            val p0 = saved ?: Profile()
            val p = p0.copy(hangUp = false, zoom = 0, rec = false, voice = 0, pads = p0.pads.ifEmpty { defaultPads(w, h) })
            snap = withContext(Dispatchers.IO) { Features.snapshot() }
            Core.profile.value = p
            prev = p
            Core.inGame.value = true
            Features.suppressStock()
            ov.showHandles()
            ov.banner()
            onProfile(null, p)
            startThermal(pkg)
        }
    }

    private fun exit() {
        val pkg = game ?: return
        game = null
        Core.inGame.value = false
        val last = Core.profile.value
        val s = snap
        scope.launch { Repo.saveProfile(this@GameService, pkg, last) }
        thermalJob?.cancel()
        ov.clearAll()
        lens.stop()
        Features.stopAll()
        scope.launch(Dispatchers.IO) { Features.restore(s) }
        Core.pkg = null
        Core.editPad.value = null
    }

    // ---------------------------------------------------------- profile -> effects
    private fun onProfile(o: Profile?, n: Profile) {
        val pkg = game ?: return
        fun ch(f: (Profile) -> Any?) = o == null || f(o) != f(n)
        if (ch { it.mode }) Features.mode(pkg, n.mode)
        if (ch { it.brightness }) Features.brightness(n.brightness)
        if (ch { it.volume }) Features.volume(this, n.volume)
        if (ch { it.hz120 }) Features.hz(n.hz120)
        if (ch { it.rotLock }) Features.rot(n.rotLock, getSystemService(WindowManager::class.java).defaultDisplay.rotation)
        if (ch { it.dnd }) Features.dnd(n.dnd)
        if (ch { it.gestureLock }) Features.gesture(n.gestureLock)
        if (ch { it.hunt }) Features.hunt(n.hunt)
        if (ch { it.touchOn } || ch { it.touchResp } || ch { it.pointerSpeed }) Features.touch(n)
        if (ch { it.eqOn } || ch { it.eqGain }) Features.eq(n.eqOn, n.eqGain)
        if (ch { it.voice }) Features.voice(this, n.voice)
        if (ch { it.rec }) Features.rec(n.rec)
        if (ch { it.ping }) Features.ping(n.ping)
        if (ch { it.crossOn } || ch { it.cross }) ov.cross(n)
        if (ch { it.grid }) ov.grid(n.grid)
        if (ch { it.hangUp }) ov.hangUp(n.hangUp)
        if (ch { it.telemetry }) ov.hud(n.telemetry)
        if (ch { it.orb }) ov.orb(n.orb)
        if (ch { it.bullet }) ov.bulletLane(n.bullet)
        if (ch { it.zoom }) zoom(n.zoom)
        if (ch { it.pads }) ov.syncPads(n)
    }

    private fun zoom(z: Int) {
        if (z == 0) { lens.stop(); return }
        if (lens.active) lens.show(z)
        else try {
            startActivity(Intent(this, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) { Core.edit { it.copy(zoom = 0) } }
    }

    fun startLens(code: Int, data: Intent) {
        lens.start(code, data)
        if (lens.active) lens.show(Core.profile.value.zoom.coerceAtLeast(2))
    }

    fun mini(pkg: String) = Features.mini(this, pkg)

    // ---------------------------------------------------------- smart thermal guard
    private fun startThermal(pkg: String) {
        thermalJob?.cancel()
        thermalJob = scope.launch {
            var st = 0 // 0 idle, 1 alert up, 2 cooling, 3 ignored
            while (isActive) {
                val p = Core.profile.value
                val t = Telemetry.s.value.temp
                when (st) {
                    0 -> if (p.thermal && t >= p.thermalLimit) {
                        st = 1
                        ov.thermal(t, p.thermalLimit,
                            { st = 2; Features.mode(pkg, 1); Core.toast("COOLING · DIABLO AUTO-RESTORES") },
                            { st = 3 })
                    }
                    2 -> if (t <= p.thermalLimit - 3) {
                        st = 0
                        val m = Core.profile.value.mode
                        Features.mode(pkg, m)
                        Core.toast("COOLED · ${MODES[m]} RESTORED")
                    }
                    3 -> if (t < p.thermalLimit - 1) st = 0
                }
                delay(2000)
            }
        }
    }
}
