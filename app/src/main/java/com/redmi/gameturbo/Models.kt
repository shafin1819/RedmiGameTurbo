package com.redmi.gameturbo

import kotlinx.serialization.Serializable

val RED_INT = 0xFFE60026.toInt()
val MODES = listOf("ECO", "BALANCE", "RISE", "DIABLO")

@Serializable
data class Game(val pkg: String, val label: String)

@Serializable
data class Step(
    val type: Int = 0, // 0 tap, 1 drag
    val x1: Float = 0f, val y1: Float = 0f,
    val x2: Float = 0f, val y2: Float = 0f,
    val dur: Int = 200
)

@Serializable
data class Pad(
    val id: String,
    val x: Int = 100, val y: Int = 300,
    val size: Int = 64, val opacity: Int = 70,
    val color: Int = RED_INT, val glow: Int = 60,
    val mode: Int = 0, // 0 tap, 1 hold, 2 toggle loop
    val speed: Float = 1f,
    val on: Boolean = true,
    val steps: List<Step> = emptyList()
)

@Serializable
data class Cross(val size: Int = 18, val color: Int = RED_INT, val dx: Int = 0, val dy: Int = 0)

@Serializable
data class Profile(
    val mode: Int = 1, val brightness: Int = 60, val volume: Int = 70,
    val crossOn: Boolean = false, val cross: Cross = Cross(),
    val zoom: Int = 0, val hunt: Boolean = false, val grid: Boolean = false, val hangUp: Boolean = false,
    val hz120: Boolean = true, val telemetry: Boolean = false,
    val thermal: Boolean = true, val thermalLimit: Int = 46,
    val rotLock: Boolean = false, val rec: Boolean = false,
    val touchOn: Boolean = false, val touchResp: Int = 5, val pointerSpeed: Int = 0,
    val eqOn: Boolean = false, val eqGain: Int = 6, val voice: Int = 0,
    val bullet: Boolean = false, val dnd: Boolean = false, val gestureLock: Boolean = false,
    val ping: Boolean = false, val orb: Boolean = true, val orbX: Int = -1, val orbY: Int = 220,
    val pads: List<Pad> = emptyList()
)

fun defaultPads(w: Int, h: Int): List<Pad> = listOf(
    Pad("M1", (w * 0.78).toInt(), (h * 0.30).toInt()),
    Pad("M2", (w * 0.86).toInt(), (h * 0.42).toInt()),
    Pad("M3", (w * 0.78).toInt(), (h * 0.54).toInt()),
    Pad("M4", (w * 0.86).toInt(), (h * 0.66).toInt()),
    Pad("L1", (w * 0.05).toInt(), (h * 0.20).toInt(), color = 0xFF33C5FF.toInt()),
    Pad("R1", (w * 0.90).toInt(), (h * 0.16).toInt(), color = 0xFFFFD400.toInt())
)
