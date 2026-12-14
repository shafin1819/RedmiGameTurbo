package com.redmi.gameturbo

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Core.init(this)
        Telemetry.start(this)
        setContent { Root() }
    }

    override fun onResume() {
        super.onResume()
        Sh.bind(this)
        if (Settings.canDrawOverlays(this)) {
            try { startForegroundService(Intent(this, GameService::class.java)) } catch (_: Throwable) {}
        }
    }
}

fun hasUsage(c: Context): Boolean {
    val a = c.getSystemService(AppOpsManager::class.java)
    return a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
}

fun installed(c: Context, p: String): Boolean = try { c.packageManager.getPackageInfo(p, 0); true } catch (_: Exception) { false }

@Composable
fun Root() {
    val ctx = LocalContext.current
    val setup by remember { Repo.setupFlow(ctx) }.collectAsState(initial = null)
    var tick by remember { mutableIntStateOf(0) }
    val lo = LocalLifecycleOwner.current
    DisposableEffect(lo) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        val l1 = Shizuku.OnRequestPermissionResultListener { _, _ -> tick++ }
        val l2 = Shizuku.OnBinderReceivedListener { tick++ }
        lo.lifecycle.addObserver(o)
        Shizuku.addRequestPermissionResultListener(l1)
        Shizuku.addBinderReceivedListener(l2)
        onDispose {
            lo.lifecycle.removeObserver(o)
            Shizuku.removeRequestPermissionResultListener(l1)
            Shizuku.removeBinderReceivedListener(l2)
        }
    }
    val shiz = remember(tick) { Sh.granted() }
    val ovl = remember(tick) { Settings.canDrawOverlays(ctx) }
    val usg = remember(tick) { hasUsage(ctx) }
    LaunchedEffect(shiz, ovl, usg, setup) {
        if (shiz) { Sh.bind(ctx); Sh.grantAll(ctx) }
        if (shiz && ovl && usg) {
            if (setup == false) Repo.setSetup(ctx)
            try { ctx.startForegroundService(Intent(ctx, GameService::class.java)) } catch (_: Throwable) {}
        }
    }
    Box(Modifier.fillMaxSize().carbon()) {
        when (setup) {
            null -> {}
            true -> Lobby()
            false -> Gate(shiz, ovl, usg)
        }
    }
}

@Composable
fun BrandBar(sub: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(painterResource(R.drawable.redmi_logo), null, Modifier.size(48.dp))
        Column {
            Text("REDMI", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Text("GAME TURBO 4 PRO", color = NEON, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            Text(sub, color = DIM, fontSize = 9.sp)
        }
    }
}

@Composable
fun Gate(shiz: Boolean, ovl: Boolean, usg: Boolean) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BrandBar("ONE-TIME ACCESS GATE")
        Spacer(Modifier.height(16.dp))
        CyberTile("SHIZUKU", shiz, Modifier.fillMaxWidth(), sub = if (shiz) "GRANTED" else if (Sh.available()) "TAP TO GRANT" else "START SHIZUKU FIRST") {
            if (!Sh.available()) {
                val i = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                if (i != null) ctx.startActivity(i) else Core.toast("INSTALL + START SHIZUKU")
            } else Sh.request()
        }
        CyberTile("DISPLAY OVER OTHER APPS", ovl, Modifier.fillMaxWidth(), sub = if (ovl) "GRANTED" else "TAP TO GRANT") {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }
        CyberTile("USAGE ACCESS", usg, Modifier.fillMaxWidth(), sub = if (usg) "GRANTED" else "TAP TO GRANT") {
            try { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
            catch (_: Exception) { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }
        Text("Once all three are granted this gate never appears again — the app boots straight into the Game Lobby.", color = DIM, fontSize = 10.sp)
    }
}

@Composable
fun StartButton(onClick: () -> Unit) {
    val click by rememberUpdatedState(onClick)
    val tr = rememberInfiniteTransition(label = "chev")
    val a by tr.animateFloat(0.25f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(Para(22f))
            .background(Brush.horizontalGradient(listOf(Color(0xFF7A0014), NEON, Color(0xFF7A0014))))
            .pointerInput(Unit) { detectTapGestures { click() } },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(">>", color = Color.White.copy(alpha = a), fontSize = 22.sp, fontWeight = FontWeight.Black)
            Text("START GAME", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
            Text("<<", color = Color.White.copy(alpha = a), fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun GameCard(g: Game, sel: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val click by rememberUpdatedState(onClick)
    val prof by produceState<Profile?>(null, g.pkg) { value = Repo.profile(ctx, g.pkg) }
    val icon = remember(g.pkg) { runCatching { ctx.packageManager.getApplicationIcon(g.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    val shape = remember { Para(18f) }
    Box(
        Modifier.fillMaxWidth().padding(start = if (sel) 4.dp else 22.dp, end = if (sel) 22.dp else 4.dp)
            .graphicsLayer { rotationY = -9f; cameraDistance = 16f * density; transformOrigin = TransformOrigin(1f, 0.5f) }
            .clip(shape).carbon().border(1.5.dp, if (sel) NEON else EDGE, shape)
            .pointerInput(Unit) { detectTapGestures { click() } }.padding(horizontal = 26.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            icon?.let { Image(it, null, Modifier.size(52.dp)) }
            Column {
                Text(g.label.uppercase(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                val pr = prof
                Text(
                    "PROFILE · ${MODES[pr?.mode ?: 1]} · ${if (pr?.hz120 != false) "120Hz" else "60Hz"} · ${pr?.pads?.count { it.steps.isNotEmpty() } ?: 0} MACROS",
                    color = if (sel) NEON else DIM, fontSize = 9.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun Lobby() {
    val ctx = LocalContext.current
    val sc = rememberCoroutineScope()
    val tel by Telemetry.s.collectAsState()
    var games by remember { mutableStateOf<List<Game>>(emptyList()) }
    var sel by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        games = Repo.games(ctx)
        sel = games.firstOrNull { installed(ctx, it.pkg) }?.pkg
    }
    val shown = games.filter { installed(ctx, it.pkg) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BrandBar("SLANTED 3D GAME LOBBY")
        Row(
            Modifier.fillMaxWidth().clip(Chamfer(8f)).background(OFFC).border(1.dp, EDGE, Chamfer(8f)).padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val cpu = if (tel.cpuMhz > 0) tel.cpuMhz / 1000f else 3.21f
            Text("CPU ${String.format(Locale.US, "%.2f", cpu)}GHz", color = INK, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("ADRENO 825 ${if (tel.gpuMhz > 0) "${tel.gpuMhz}MHz" else ""}", color = INK, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("${"%.1f".format(tel.temp)}°C", color = NEON, fontSize = 9.sp, fontWeight = FontWeight.Black)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shown, key = { it.pkg }) { g -> GameCard(g, g.pkg == sel) { sel = g.pkg } }
            item { CyberTile("+ ADD GAME", false, Modifier.fillMaxWidth().padding(horizontal = 14.dp), sub = "ANY INSTALLED APP") { picker = true } }
        }
        StartButton {
            val p = sel
            if (p == null) Core.toast("SELECT A GAME")
            else {
                try { ctx.startForegroundService(Intent(ctx, GameService::class.java).putExtra("pkg", p)) } catch (_: Throwable) {}
                ctx.packageManager.getLaunchIntentForPackage(p)?.let { ctx.startActivity(it) }
            }
        }
    }
    if (picker) {
        val apps = remember {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            ctx.packageManager.queryIntentActivities(i, 0)
                .map { Game(it.activityInfo.packageName, it.loadLabel(ctx.packageManager).toString()) }
                .filter { it.pkg != ctx.packageName }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
        }
        Box(Modifier.fillMaxSize().background(Color(0xEE000000)).pointerInput(Unit) { detectTapGestures { picker = false } }) {
            LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(apps, key = { it.pkg }) { a ->
                    CyberTile(a.label.uppercase(), games.any { it.pkg == a.pkg }, Modifier.fillMaxWidth(), sub = a.pkg) {
                        sc.launch {
                            val n = if (games.any { it.pkg == a.pkg }) games else games + a
                            games = n; Repo.saveGames(ctx, n); sel = a.pkg; picker = false
                            ctx.startForegroundService(Intent(ctx, GameService::class.java))
                        }
                    }
                }
            }
        }
    }
}
