package com.scanner.obd.ui

import kotlin.math.roundToLong

private const val STANDSTILL_KMH = 1.0

/** A timed run: between two speeds, or over a distance from a standstill. */
enum class PerfGoal(val label: String, val fromKmh: Double = 0.0, val toKmh: Double = 0.0, val metres: Double = 0.0) {
    ZERO_TO_100("0–100", toKmh = 100.0),
    FROM_80_TO_120("80–120", fromKmh = 80.0, toKmh = 120.0),
    BRAKE_100_TO_0("100–0", fromKmh = 100.0),
    EIGHTH_MILE("201 m", metres = 201.0),
    QUARTER_MILE("402 m", metres = 402.0),
}

/**
 * Times one run from speed samples. It starts and stops by itself and, between two samples,
 * assumes the speed changed evenly. The result stays until a new run is created.
 */
class PerfRun(val goal: PerfGoal) {
    private var lastMs = 0L
    private var lastKmh: Double? = null
    private var startMs: Double? = null
    private var travelled = 0.0

    var resultMs: Long? = null
        private set

    val running get() = resultMs == null && startMs != null &&
        (goal == PerfGoal.FROM_80_TO_120 || goal == PerfGoal.BRAKE_100_TO_0 || travelled > 0.0 || (lastKmh ?: 0.0) > STANDSTILL_KMH)

    fun elapsedMs(nowMs: Long): Long = resultMs ?: startMs?.takeIf { running }?.let { (nowMs - it).roundToLong() } ?: 0L

    fun sample(timeMs: Long, kmh: Double) {
        if (resultMs != null) return
        val before = lastKmh
        val beforeMs = lastMs
        lastMs = timeMs
        lastKmh = kmh

        // when the speed passed [target] between the two last samples
        fun crossing(target: Double) = beforeMs + (target - before!!) / (kmh - before) * (timeMs - beforeMs)

        fun finish(endMs: Double) {
            resultMs = startMs?.let { (endMs - it).roundToLong() }
        }

        when {
            goal == PerfGoal.BRAKE_100_TO_0 -> {
                if (kmh >= goal.fromKmh) startMs = null
                else if (before != null && before >= goal.fromKmh) startMs = crossing(goal.fromKmh)
                if (kmh <= STANDSTILL_KMH) finish(timeMs.toDouble())
            }

            goal.fromKmh > 0 -> {
                if (kmh < goal.fromKmh) startMs = null
                else if (before != null && before < goal.fromKmh) startMs = crossing(goal.fromKmh)
                if (before != null && before < goal.toKmh && kmh >= goal.toKmh) finish(crossing(goal.toKmh))
            }

            kmh <= STANDSTILL_KMH -> {
                startMs = timeMs.toDouble()
                travelled = 0.0
            }

            startMs == null || before == null -> Unit

            goal.metres > 0 -> {
                val step = (before + kmh) / 2 / 3.6 * (timeMs - beforeMs) / 1000.0
                if (travelled + step >= goal.metres) {
                    finish(beforeMs + (goal.metres - travelled) / step * (timeMs - beforeMs))
                }
                travelled += step
            }

            kmh >= goal.toKmh -> finish(crossing(goal.toKmh))
        }
    }
}
