package com.scanner.obd.ui

import androidx.annotation.DrawableRes
import com.fr3ts0n.ecu.gui.androbd.R

/** Paint of the car drawn by the electric look. */
enum class CarPaint(val label: String, val argb: Long, @DrawableRes val side: Int, @DrawableRes val rear: Int) {
    SILVER("Prata", 0xFFC4CAD0, R.drawable.ev_side_silver, R.drawable.ev_rear_silver),
    WHITE("Branco", 0xFFF6F7F8, R.drawable.ev_side_white, R.drawable.ev_rear_white),
    BLACK("Preto", 0xFF15181C, R.drawable.ev_side_black, R.drawable.ev_rear_black),
    RED("Vermelho", 0xFFC2242A, R.drawable.ev_side_red, R.drawable.ev_rear_red),
    BLUE("Azul", 0xFF1F56B8, R.drawable.ev_side_blue, R.drawable.ev_rear_blue),
    GRAY("Cinza", 0xFF5C636B, R.drawable.ev_side_gray, R.drawable.ev_rear_gray),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: SILVER
    }
}

/** Part of the car lit up for a trouble code. [NONE] when the code does not point to one of the drawn parts. */
enum class FaultArea(@DrawableRes val night: Int, @DrawableRes val day: Int) {
    ENGINE(R.drawable.ev_xray_engine_night, R.drawable.ev_xray_engine_day),
    WHEELS(R.drawable.ev_xray_wheels_night, R.drawable.ev_xray_wheels_day),
    NONE(R.drawable.ev_xray_none_night, R.drawable.ev_xray_none_day),
}

private val WHEEL_CODE = Regex("C00[3-4][0-9A-F]")
private val ENGINE_CODE = Regex("P0[0-3][0-9A-F]{2}")

/**
 * Only the standard ranges that really name a place: P00xx to P03xx are fuel, air, ignition and
 * misfire, C003x and C004x are wheel sensors and brakes. Maker-specific codes can mean anything.
 */
fun faultArea(code: String): FaultArea {
    val clean = code.trim().uppercase()
    return when {
        ENGINE_CODE.matches(clean) -> FaultArea.ENGINE
        WHEEL_CODE.matches(clean) -> FaultArea.WHEELS
        else -> FaultArea.NONE
    }
}

/** The manoeuvre that comes after [step], with the metres between the two. */
fun stepAfter(steps: List<RouteStep>, step: RouteStep?): Pair<RouteStep, Double>? {
    val index = steps.indexOf(step ?: return null)
    val next = if (index < 0) null else steps.getOrNull(index + 1)
    return next?.let { it to (it.startAt - step.startAt) }
}
