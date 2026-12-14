package com.redmi.gameturbo

import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val SWATCH = listOf(0xFFE60026, 0xFF33C5FF, 0xFF39FF14, 0xFFFFD400, 0xFFFFFFFF, 0xFFB44CFF).map { it.toInt() }

// ---------------------------------------------------------------- startup banner (laser-emerge from upper-left handle)
@Composable
fun Banner(w: Float, h: Float, done: () -> Unit) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        p.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
        delay(2500)
        p.animateTo(0f, tween(420))
        done()
    }
    val sh = remember { Chamfer(14f) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.graphicsLayer {
                val v = p.value
                translationX = -w * 0.46f * (1f - v)
                translationY = -h * 0.40f * (1f - v)
                scaleX = v.coerceAtLeast(0.001f)
                scaleY = ((v - 0.35f) / 0.65f).coerceIn(0.04f, 1f)
                transformOrigin = TransformOrigin(0f, 0.5f)
                alpha = (v * 3f).coerceIn(0f, 1f)
            }.clip(sh).background(Color(0xF0100408)).border(1.5.dp, NEON, sh).padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(painterResource(R.drawable.redmi_logo), null, Modifier.size(46.dp))
            Spinner(Modifier.size(54.dp), 1f)
            Text("REDMI GAME TURBO 4 PRO • RAGE ENGINE ACTIVATED", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        }
    }
}

@Composable
fun TelemetryPill(t: Tel, modifier: Modifier = Modifier) {
    val sh = RoundedCornerShape(50)
    Row(
        modifier.clip(sh).background(Color(0xCC0B0B0F)).border(1.dp, NEON.copy(alpha = 0.6f), sh).padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(painterResource(R.drawable.redmi_logo), null, Modifier.size(18.dp))
        Text("REDMI", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Text(t.clock, color = INK, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("${t.batt}%", color = INK, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("${t.kbps} KB/s", color = INK, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        if (t.ping > 0) Text("${t.ping}ms", color = INK, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("${t.fps} FPS", color = NEON, fontSize = 10.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun HudPill() { val t by Telemetry.s.collectAsState(); TelemetryPill(t) }

@Composable
fun ThermalBar(t: Float, limit: Int, onAccept: () -> Unit, onIgnore: () -> Unit) {
    val sh = remember { Chamfer(12f) }
    Row(
        Modifier.fillMaxWidth().clip(sh).background(Color(0xB3120508)).border(1.dp, NEON, sh).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text("THERMAL ${"%.1f".format(t)}°C", color = NEON, fontSize = 12.sp, fontWeight = FontWeight.Black)
            Text("LIMIT $limit°C · ACCEPT = COOL DOWN · IGNORE = KEEP PEAK", color = DIM, fontSize = 8.sp)
        }
        CyberTile("ACCEPT", true, Modifier.width(98.dp)) { onAccept() }
        CyberTile("IGNORE", false, Modifier.width(98.dp)) { onIgnore() }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NotesWin(onClose: () -> Unit, onDrag: (Float, Float) -> Unit) {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    val last = remember { FloatArray(2) }
    LaunchedEffect(Unit) { text = Repo.notes(ctx) }
    val sh = remember { Chamfer(12f) }
    Column(Modifier.fillMaxSize().clip(sh).background(Color(0xEE0B0B0F)).border(1.dp, NEON, sh)) {
        Row(
            Modifier.fillMaxWidth().height(32.dp).background(Color(0x33E60026)).padding(start = 10.dp)
                .pointerInteropFilter { e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> { last[0] = e.rawX; last[1] = e.rawY }
                        MotionEvent.ACTION_MOVE -> { onDrag(e.rawX - last[0], e.rawY - last[1]); last[0] = e.rawX; last[1] = e.rawY }
                    }
                    true
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("GAME NOTES", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text("✕", color = NEON, fontSize = 14.sp, modifier = Modifier.pointerInput(Unit) { detectTapGestures { onClose() } }.padding(horizontal = 12.dp, vertical = 6.dp))
        }
        BasicTextField(
            text, { text = it; sc.launch { Repo.saveNotes(ctx, it) } }, Modifier.fillMaxSize().padding(8.dp),
            textStyle = TextStyle(color = Color.White, fontSize = 13.sp), cursorBrush = SolidColor(NEON)
        )
    }
}

// ---------------------------------------------------------------- dual-wing overlay
@Composable
fun Wings(svc: GameService, onClosed: () -> Unit) {
    val p by Core.profile.collectAsState()
    val tel by Telemetry.s.collectAsState()
    val edit by Core.editPad.collectAsState()
    var show by remember { mutableStateOf(false) }
    val sc = rememberCoroutineScope()
    val close: () -> Unit = { if (show) { show = false; sc.launch { delay(260); onClosed() } } }
    LaunchedEffect(Unit) { show = true }
    val sp = spring<IntOffset>(0.8f, 380f)
    Box(Modifier.fillMaxSize().background(Color(0x77000000)).pointerInput(Unit) { detectTapGestures { close() } }) {
        AnimatedVisibility(show, Modifier.align(Alignment.CenterStart), enter = slideInHorizontally(sp) { -it } + fadeIn(), exit = slideOutHorizontally { -it } + fadeOut()) {
            LeftWing(p, tel, edit, svc, close)
        }
        AnimatedVisibility(show, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally(sp) { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
            RightWing(p, tel, svc, close)
        }
        AnimatedVisibility(show, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), enter = fadeIn() + slideInVertically { it }, exit = fadeOut()) {
            TelemetryPill(tel)
        }
    }
}

@Composable
fun Brand(close: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(R.drawable.redmi_logo), null, Modifier.size(28.dp))
        Column(Modifier.weight(1f)) {
            Text("REDMI", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
            Text("GAME TURBO 4 PRO", color = NEON, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
        }
        MiniChip("✕", false, Modifier.width(34.dp)) { close() }
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val sh = remember { Chamfer(8f) }
    Column(
        Modifier.fillMaxWidth().clip(sh).background(Color(0xFF0E0E12)).border(1.dp, EDGE, sh).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content
    )
}

@Composable
fun Swatches(sel: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        SWATCH.forEach { c ->
            val sh = remember { Chamfer(5f) }
            Box(
                Modifier.weight(1f).height(24.dp).clip(sh).background(Color(c)).border(if (c == sel) 2.dp else 0.dp, Color.White, sh)
                    .pointerInput(Unit) { detectTapGestures { onPick(c) } }
            )
        }
    }
}

@Composable
fun CrossPanel(c: Cross) {
    Panel {
        SegRail("SIZE", c.size.toFloat(), 6f, 60f) { v -> Core.edit { s -> s.copy(cross = s.cross.copy(size = v.roundToInt())) } }
        SegRail("X OFFSET", c.dx.toFloat(), -200f, 200f) { v -> Core.edit { s -> s.copy(cross = s.cross.copy(dx = v.roundToInt())) } }
        SegRail("Y OFFSET", c.dy.toFloat(), -200f, 200f) { v -> Core.edit { s -> s.copy(cross = s.cross.copy(dy = v.roundToInt())) } }
        Swatches(c.color) { col -> Core.edit { s -> s.copy(cross = s.cross.copy(color = col)) } }
    }
}

@Composable
fun MacroPanel(p: Profile, sel: String, svc: GameService, close: () -> Unit) {
    val pad = p.pads.firstOrNull { it.id == sel } ?: return
    fun set(f: (Pad) -> Pad) = Core.edit { s -> s.copy(pads = s.pads.map { if (it.id == sel) f(it) else it }) }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            p.pads.forEach { q -> MiniChip(q.id, q.id == sel, Modifier.weight(1f)) { Core.editPad.value = q.id } }
        }
        SegRail("OPACITY (0 = INVISIBLE)", pad.opacity.toFloat(), 0f, 100f) { v -> set { it.copy(opacity = v.roundToInt()) } }
        SegRail("SIZE", pad.size.toFloat(), 40f, 120f) { v -> set { it.copy(size = v.roundToInt()) } }
        SegRail("GLOW", pad.glow.toFloat(), 0f, 100f) { v -> set { it.copy(glow = v.roundToInt()) } }
        SegRail("SPEED", pad.speed, 0.2f, 5f, show = "x" + String.format(Locale.US, "%.1f", pad.speed)) { v -> set { it.copy(speed = (v * 10).roundToInt() / 10f) } }
        Swatches(pad.color) { c -> set { it.copy(color = c) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CyberTile("MODE", true, Modifier.weight(1f), sub = listOf("TAP", "HOLD", "TOGGLE LOOP")[pad.mode]) { set { it.copy(mode = (it.mode + 1) % 3) } }
            CyberTile("PAD", pad.on, Modifier.weight(1f), sub = if (pad.on) "ENABLED" else "DISABLED") { set { it.copy(on = !it.on) } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CyberTile("+ REC STEP", false, Modifier.weight(1f), sub = "${pad.steps.size} STEPS") { close(); svc.ov.record(sel) }
            CyberTile("CLEAR", false, Modifier.weight(1f), sub = "WIPE STEPS") { set { it.copy(steps = emptyList()) } }
        }
    }
}

@Composable
fun LeftWing(p: Profile, t: Tel, edit: String?, svc: GameService, close: () -> Unit) {
    val sh = remember { Chamfer(16f) }
    Row(
        Modifier.width(318.dp).fillMaxHeight().padding(8.dp).clip(sh).carbon().border(1.dp, NEON.copy(alpha = 0.55f), sh)
            .pointerInput(Unit) { detectTapGestures { } }.padding(8.dp)
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Brand(close)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Turbine("CPU", String.format(Locale.US, "%.2f", (if (t.cpuMhz > 0) t.cpuMhz else 3210) / 1000f), "3.21 GHz MAX", t.cpuMhz / 3210f)
                Turbine("GPU", if (t.gpuMhz > 0) "${t.gpuMhz}" else "825", if (p.hz120) "ADRENO 825 · 120Hz LOCK" else "ADRENO 825", t.gpuBusy / 100f)
            }
            MODES.chunked(2).forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEachIndexed { c, m -> HexBtn(m, p.mode == r * 2 + c, Modifier.weight(1f)) { Core.edit { s -> s.copy(mode = r * 2 + c) } } }
                }
            }
            CyberTile("AI DYNAMIC CROSSHAIR", p.crossOn, Modifier.fillMaxWidth(), sub = "SIZE · COLOR · X/Y") { Core.edit { s -> s.copy(crossOn = !s.crossOn) } }
            if (p.crossOn) CrossPanel(p.cross)
            CyberTile("SCOUT ZOOM LENS", p.zoom > 0, Modifier.fillMaxWidth(), sub = if (p.zoom == 0) "OFF · TAP = 2x / 4x" else "${p.zoom}x ACTIVE") {
                Core.edit { s -> s.copy(zoom = when (s.zoom) { 0 -> 2; 2 -> 4; else -> 0 }) }
            }
            CyberTile("HUNT VISION", p.hunt, Modifier.fillMaxWidth(), sub = "HIGH-CONTRAST FILTER") { Core.edit { s -> s.copy(hunt = !s.hunt) } }
            CyberTile("AUXILIARY GRID", p.grid, Modifier.fillMaxWidth(), sub = "THIRDS + CENTER") { Core.edit { s -> s.copy(grid = !s.grid) } }
            CyberTile("SCREEN HANG-UP", false, Modifier.fillMaxWidth(), sub = "PITCH BLACK AFK · DOUBLE TAP WAKE") { close(); Core.edit { s -> s.copy(hangUp = true) } }
            CyberTile("MACRO PADS", edit != null, Modifier.fillMaxWidth(), sub = "M1–M4 · L1 · R1 · DRAG TO PLACE") { Core.editPad.value = if (edit == null) "M1" else null }
            if (edit != null) MacroPanel(p, edit, svc, close)
            Spacer(Modifier.height(40.dp))
        }
        VBar("BRT", p.brightness, Modifier.fillMaxHeight().padding(start = 6.dp)) { v -> Core.edit { s -> s.copy(brightness = v) } }
    }
}

private class T(
    val label: String, val on: Boolean, val sub: String? = null, val long: (() -> Unit)? = null,
    val panel: (@Composable ColumnScope.() -> Unit)? = null, val click: () -> Unit
)

@Composable
fun RightWing(p: Profile, t: Tel, svc: GameService, close: () -> Unit) {
    val sh = remember { Chamfer(16f) }
    val minis = listOf("CHROME" to "com.android.chrome", "WHATSAPP" to "com.whatsapp", "DISCORD" to "com.discord", "GAME NOTES" to "notes")
    val tiles = listOf(
        T("120Hz FORCE LOCK", p.hz120, "MIN = PEAK = 120") { Core.edit { s -> s.copy(hz120 = !s.hz120) } },
        T("LIVE TELEMETRY", p.telemetry, "FLOATING HUD") { Core.edit { s -> s.copy(telemetry = !s.telemetry) } },
        T("SMART THERMAL GUARD", p.thermal, "${"%.1f".format(t.temp)}°C · LIMIT ${p.thermalLimit}°C", panel = {
            Panel { SegRail("ALERT AT", p.thermalLimit.toFloat(), 42f, 52f, show = "${p.thermalLimit}°C") { v -> Core.edit { s -> s.copy(thermalLimit = v.roundToInt()) } } }
        }) { Core.edit { s -> s.copy(thermal = !s.thermal) } },
        T("ROTATION LOCK", p.rotLock, "LANDSCAPE HOLD") { Core.edit { s -> s.copy(rotLock = !s.rotLock) } },
        T("CLIP / REC", p.rec, if (p.rec) "BUFFER ON · HOLD = SAVE" else "TAP = START BUFFER", long = { Features.clip() }) { Core.edit { s -> s.copy(rec = !s.rec) } },
        T("RAM PURGE", false, "am kill-all") { Features.purge() },
        T("TOUCH · POINTER TUNER", p.touchOn, "RESPONSE + SPEED", panel = {
            Panel {
                SegRail("TOUCH RESPONSE", p.touchResp.toFloat(), 0f, 10f) { v -> Core.edit { s -> s.copy(touchResp = v.roundToInt()) } }
                SegRail("POINTER SPEED", p.pointerSpeed.toFloat(), -7f, 7f) { v -> Core.edit { s -> s.copy(pointerSpeed = v.roundToInt()) } }
            }
        }) { Core.edit { s -> s.copy(touchOn = !s.touchOn) } },
        T("FOOTSTEP EQ", p.eqOn, "2kHz – 4kHz", panel = {
            Panel { SegRail("BOOST", p.eqGain.toFloat(), 0f, 15f, show = "+${p.eqGain} dB") { v -> Core.edit { s -> s.copy(eqGain = v.roundToInt()) } } }
        }) { Core.edit { s -> s.copy(eqOn = !s.eqOn) } },
        T("VOICE CHANGER", p.voice > 0, listOf("OFF", "DEEP", "CYBER", "STUDIO")[p.voice]) { Core.edit { s -> s.copy(voice = (s.voice + 1) % 4) } },
        T("BULLET SHIELD", p.bullet, "TRANSLUCENT BARRAGE") { Core.edit { s -> s.copy(bullet = !s.bullet) } },
        T("NO-CALLS DND", p.dnd, "SILENCE ALL") { Core.edit { s -> s.copy(dnd = !s.dnd) } },
        T("GESTURE LOCK", p.gestureLock, "HIDE NAV LINE") { Core.edit { s -> s.copy(gestureLock = !s.gestureLock) } },
        T("PING GUARD", p.ping, if (p.ping && t.ping > 0) "${t.ping} ms" else "8.8.8.8") { Core.edit { s -> s.copy(ping = !s.ping) } },
        T("MORA FLOATING ORB", p.orb, "QUICK-OPEN ORB") { Core.edit { s -> s.copy(orb = !s.orb) } }
    )
    Row(
        Modifier.width(336.dp).fillMaxHeight().padding(8.dp).clip(sh).carbon().border(1.dp, NEON.copy(alpha = 0.55f), sh)
            .pointerInput(Unit) { detectTapGestures { } }.padding(8.dp)
    ) {
        VBar("VOL", p.volume, Modifier.fillMaxHeight().padding(end = 6.dp)) { v -> Core.edit { s -> s.copy(volume = v) } }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("FREE-FORM MINI-APPS", color = DIM, fontSize = 9.sp, fontWeight = FontWeight.Black)
            minis.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { (label, pkg) ->
                        CyberTile(label, false, Modifier.weight(1f), sub = "FLOATING") {
                            close()
                            if (pkg == "notes") svc.ov.notes() else svc.mini(pkg)
                        }
                    }
                }
            }
            tiles.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { x -> CyberTile(x.label, x.on, Modifier.weight(1f), x.sub, x.long, x.click) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                row.forEach { x -> if (x.on) x.panel?.let { pn -> Panel { pn() } } }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}
