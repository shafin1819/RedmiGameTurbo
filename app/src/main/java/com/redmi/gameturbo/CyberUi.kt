package com.redmi.gameturbo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

val NEON = Color(0xFFE60026)
val ON_FILL = Color(0x33E60026)
val OFFC = Color(0xFF141418)
val EDGE = Color(0xFF2A2A33)
val INK = Color(0xFFEDEDF2)
val DIM = Color(0xFF8A8A96)

/** 45-degree chamfer, top-left and bottom-right corners. */
class Chamfer(private val cutDp: Float = 10f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cutDp.dp.toPx() }
        return Outline.Generic(Path().apply {
            moveTo(c, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - c)
            lineTo(size.width - c, size.height); lineTo(0f, size.height); lineTo(0f, c); close()
        })
    }
}

class Para(private val skewDp: Float = 16f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { skewDp.dp.toPx() }
        return Outline.Generic(Path().apply {
            moveTo(s, 0f); lineTo(size.width, 0f); lineTo(size.width - s, size.height); lineTo(0f, size.height); close()
        })
    }
}

object HexShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height
        return Outline.Generic(Path().apply {
            moveTo(w * 0.16f, 0f); lineTo(w * 0.84f, 0f); lineTo(w, h / 2); lineTo(w * 0.84f, h); lineTo(w * 0.16f, h); lineTo(0f, h / 2); close()
        })
    }
}

fun Modifier.carbon(): Modifier = drawWithCache {
    val a = Color(0xFF111116)
    val b = Color(0xFF1A1A21)
    onDrawBehind {
        drawRect(Color(0xFF09090C))
        val step = 6.dp.toPx()
        var x = -size.height
        while (x < size.width) { drawLine(a, Offset(x, 0f), Offset(x + size.height, size.height), 3f); x += step }
        x = 0f
        while (x < size.width + size.height) { drawLine(b, Offset(x, 0f), Offset(x - size.height, size.height), 3f); x += step * 2 }
    }
}

@Composable
fun CyberTile(
    label: String, on: Boolean, modifier: Modifier = Modifier, sub: String? = null,
    onLong: (() -> Unit)? = null, onClick: () -> Unit
) {
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    val shape = remember { Chamfer(9f) }
    Box(
        modifier.heightIn(min = 44.dp).clip(shape).background(if (on) ON_FILL else OFFC)
            .border(1.dp, if (on) NEON else EDGE, shape)
            .pointerInput(Unit) { detectTapGestures(onLongPress = { long?.invoke() }, onTap = { click() }) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(Modifier.padding(end = 12.dp)) {
            Text(label, color = if (on) Color.White else INK, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
            if (sub != null) Text(sub, color = if (on) NEON else DIM, fontSize = 8.sp)
        }
        Canvas(Modifier.align(Alignment.CenterEnd).size(10.dp, 16.dp)) {
            val p = Path().apply { moveTo(size.width * 0.4f, 0f); lineTo(size.width, 0f); lineTo(size.width * 0.6f, size.height); lineTo(0f, size.height); close() }
            drawPath(p, if (on) NEON else EDGE)
        }
    }
}

@Composable
fun MiniChip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val click by rememberUpdatedState(onClick)
    val shape = remember { Chamfer(6f) }
    Box(
        modifier.height(30.dp).clip(shape).background(if (on) ON_FILL else OFFC).border(1.dp, if (on) NEON else EDGE, shape)
            .pointerInput(Unit) { detectTapGestures { click() } },
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (on) Color.White else INK, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun HexBtn(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val click by rememberUpdatedState(onClick)
    Box(
        modifier.height(40.dp).clip(HexShape).background(if (on) NEON.copy(alpha = 0.38f) else OFFC)
            .border(1.dp, if (on) NEON else EDGE, HexShape).pointerInput(Unit) { detectTapGestures { click() } },
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (on) Color.White else INK, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp) }
}

/** Segmented diagonal neon rail (horizontal, touch-drag). */
@Composable
fun SegRail(
    label: String, value: Float, min: Float, max: Float, modifier: Modifier = Modifier,
    show: String = value.roundToInt().toString(), onChange: (Float) -> Unit
) {
    val cb by rememberUpdatedState(onChange)
    var w by remember { mutableFloatStateOf(1f) }
    fun at(x: Float) { cb(min + (x / w).coerceIn(0f, 1f) * (max - min)) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = DIM, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(show, color = NEON, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Canvas(
            Modifier.fillMaxWidth().height(20.dp).onSizeChanged { w = it.width.toFloat() }
                .pointerInput(Unit) { detectTapGestures { at(it.x) } }
                .pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { at(it.x) }) { c, _ -> c.consume(); at(c.position.x) } }
        ) {
            val n = 18
            val gap = 3.dp.toPx(); val sk = 5.dp.toPx()
            val sw = (size.width - gap * (n - 1) - sk) / n
            val f = ((value - min) / (max - min)).coerceIn(0f, 1f)
            for (i in 0 until n) {
                val x = i * (sw + gap)
                val p = Path().apply { moveTo(x + sk, 0f); lineTo(x + sk + sw, 0f); lineTo(x + sw, size.height); lineTo(x, size.height); close() }
                drawPath(p, if (i < f * n) NEON else Color(0xFF24242C))
            }
        }
    }
}

/** Vertical touch-drag bar (brightness / volume). */
@Composable
fun VBar(tag: String, value: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val cb by rememberUpdatedState(onChange)
    var h by remember { mutableFloatStateOf(1f) }
    fun at(y: Float) { cb(((1f - (y / h).coerceIn(0f, 1f)) * 100).roundToInt()) }
    Column(modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tag, color = NEON, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Canvas(
            Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp).onSizeChanged { h = it.height.toFloat() }
                .pointerInput(Unit) { detectTapGestures { at(it.y) } }
                .pointerInput(Unit) { detectVerticalDragGestures(onDragStart = { at(it.y) }) { c, _ -> c.consume(); at(c.position.y) } }
        ) {
            val n = 22
            val gap = 3.dp.toPx(); val sk = 6.dp.toPx()
            val sh = (size.height - gap * (n - 1)) / n
            for (i in 0 until n) {
                val y = size.height - (i + 1) * sh - i * gap
                val p = Path().apply { moveTo(sk, y); lineTo(size.width, y); lineTo(size.width - sk, y + sh); lineTo(0f, y + sh); close() }
                drawPath(p, if (i < value / 100f * n) NEON else Color(0xFF24242C))
            }
        }
        Text("$value", color = INK, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Spinner(modifier: Modifier = Modifier, load: Float = 0.6f) {
    var ang by remember { mutableFloatStateOf(0f) }
    val ld by rememberUpdatedState(load)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                if (last != 0L) ang = (ang + (70f + 520f * ld.coerceIn(0f, 1f)) * (t - last) / 1e9f) % 360f
                last = t
            }
        }
    }
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f
        drawCircle(Color(0xFF0C0C10), r)
        drawCircle(Color(0xFF3A0008), r * 0.96f, style = Stroke(3.dp.toPx()))
        drawArc(NEON, -90f, 360f * ld.coerceIn(0f, 1f), false, topLeft = Offset(c.x - r * 0.88f, c.y - r * 0.88f), size = Size(r * 1.76f, r * 1.76f), style = Stroke(3.dp.toPx()))
        rotate(ang, c) {
            for (i in 0 until 8) rotate(i * 45f, c) {
                val b = Path().apply {
                    moveTo(c.x + r * 0.2f, c.y); lineTo(c.x + r * 0.74f, c.y - r * 0.24f); lineTo(c.x + r * 0.74f, c.y + r * 0.06f); close()
                }
                drawPath(b, Color(0xFFB0001E))
            }
        }
        drawCircle(Color(0xFF1A1A20), r * 0.2f)
        drawCircle(NEON, r * 0.2f, style = Stroke(2.dp.toPx()))
    }
}

/** 3D-tilted rotating turbine disc gauge. */
@Composable
fun Turbine(title: String, big: String, small: String, load: Float, modifier: Modifier = Modifier) {
    Column(modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(96.dp).graphicsLayer { rotationX = 14f; rotationY = -16f; cameraDistance = 14f * density },
            contentAlignment = Alignment.Center
        ) {
            Spinner(Modifier.fillMaxSize(), load)
            Text(big, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
        Text(title, color = NEON, fontSize = 11.sp, fontWeight = FontWeight.Black)
        Text(small, color = DIM, fontSize = 8.sp)
    }
}
