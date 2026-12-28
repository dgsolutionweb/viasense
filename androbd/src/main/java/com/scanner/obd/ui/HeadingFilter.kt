package com.scanner.obd.ui

import kotlin.math.abs

/** below this (about 9 km/h) the GPS direction is mostly noise */
private const val STEADY_SPEED = 2.5f
private const val TREMBLE_DEGREES = 5f
private const val SAME_STREET_DEGREES = 35f

private fun apart(a: Float, b: Float) = abs((a - b + 540f).mod(360f) - 180f)

/** Turns raw GPS bearings into the direction the map should point to. */
class HeadingFilter {
    private var held: Float? = null

    /** [street] is the direction of the route under the car, when there is one. */
    fun next(speed: Float?, bearing: Float?, street: Float? = null): Float? {
        if (speed == null || bearing == null || speed < STEADY_SPEED) return held
        val aligned = if (street != null && apart(bearing, street) <= SAME_STREET_DEGREES) street else bearing
        val last = held
        if (last == null || apart(aligned, last) > TREMBLE_DEGREES) held = aligned
        return held
    }
}
