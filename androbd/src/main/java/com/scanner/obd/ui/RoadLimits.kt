package com.scanner.obd.ui

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A street as OpenStreetMap draws it, with the limit in each direction when somebody mapped it. */
class Road(val points: List<Pair<Double, Double>>, val forward: Int?, val backward: Int?, val oneWay: Boolean)

/** Side of the squares the streets are fetched in: about 2 km. */
const val ROAD_CELL_DEGREES = 0.02

data class RoadCell(val row: Int, val column: Int) {
    val south get() = row * ROAD_CELL_DEGREES
    val west get() = column * ROAD_CELL_DEGREES

    companion object {
        fun at(lat: Double, lon: Double) = RoadCell(floor(lat / ROAD_CELL_DEGREES).toInt(), floor(lon / ROAD_CELL_DEGREES).toInt())
    }
}

/** OpenStreetMap limits in km/h: "60", "60 km/h", "30 mph". Anything else ("signals", "none") is unknown. */
fun parseMaxSpeed(value: String?): Int? {
    val match = Regex("""^(\d{1,3})\s*(mph|km/h|kmh)?$""").find(value?.trim().orEmpty()) ?: return null
    val number = match.groupValues[1].toInt()
    return (if (match.groupValues[2] == "mph") (number * 1.609344).roundToInt() else number).takeIf { it in 5..140 }
}

sealed interface LimitMatch {
    data class Known(val kmh: Int) : LimitMatch
    /** on a street nobody gave a limit to, or on no street at all */
    data object Unknown : LimitMatch
    /** streets with different limits side by side, or a corner: a guess could be wrong */
    data object Unclear : LimitMatch
}

private const val MAX_METRES = 25.0
private const val MAX_ANGLE = 35.0
private const val CLEAR_BY = 10.0

/** The limit of the street the car is on, going by position and heading. */
fun limitAt(roads: List<Road>, lat: Double, lon: Double, bearing: Double): LimitMatch {
    val east = 111_195.0 * cos(Math.toRadians(lat))
    // best score of each limit found around, null standing for a street without one
    val best = HashMap<Int?, Double>()
    roads.forEach { road ->
        for (i in 1 until road.points.size) {
            val ax = (road.points[i - 1].second - lon) * east
            val ay = (road.points[i - 1].first - lat) * 111_195.0
            val dx = (road.points[i].second - lon) * east - ax
            val dy = (road.points[i].first - lat) * 111_195.0 - ay
            val square = dx * dx + dy * dy
            if (square == 0.0) continue
            val along = (-(ax * dx + ay * dy) / square).coerceIn(0.0, 1.0)
            val metres = hypot(ax + along * dx, ay + along * dy)
            if (metres > MAX_METRES) continue
            val turn = abs((Math.toDegrees(atan2(dx, dy)) - bearing + 540.0).mod(360.0) - 180.0)
            val reverse = turn > 90
            if (reverse && road.oneWay) continue
            val angle = if (reverse) 180 - turn else turn
            if (angle > MAX_ANGLE) continue
            val limit = if (reverse) road.backward else road.forward
            val score = metres + angle * 0.4
            if (score < (best[limit] ?: Double.MAX_VALUE)) best[limit] = score
        }
    }
    val ranked = best.entries.sortedBy { it.value }
    val first = ranked.firstOrNull() ?: return LimitMatch.Unknown
    if (ranked.size > 1 && ranked[1].value - first.value < CLEAR_BY) return LimitMatch.Unclear
    return first.key?.let { LimitMatch.Known(it) } ?: LimitMatch.Unknown
}

/** Keeps the sign steady: it changes on the second equal answer and survives a corner. */
class LimitFilter {
    var shown: Int? = null
        private set
    private var candidate: Int? = null
    private var repeats = 0
    private var unclear = 0

    fun next(match: LimitMatch): Int? {
        if (match == LimitMatch.Unclear) {
            repeats = 0
            if (++unclear > 5) shown = null
            return shown
        }
        unclear = 0
        val value = (match as? LimitMatch.Known)?.kmh
        repeats = if (value == candidate) repeats + 1 else 1
        candidate = value
        if (repeats >= 2) shown = value
        return shown
    }

    fun clear() {
        shown = null
        candidate = null
        repeats = 0
        unclear = 0
    }
}

/** Compact text kept on the phone: one street per line. */
fun encodeRoads(roads: List<Road>): String = roads.joinToString("\n") { road ->
    val line = road.points.joinToString(" ") { (lat, lon) -> "${(lat * 1e5).roundToInt()},${(lon * 1e5).roundToInt()}" }
    "${road.forward ?: ""};${road.backward ?: ""};${if (road.oneWay) 1 else 0};$line"
}

fun decodeRoads(text: String): List<Road> = text.lineSequence().filter { it.isNotBlank() }.map { row ->
    val (forward, backward, oneWay, line) = row.split(';')
    Road(
        line.split(' ').map { point -> point.split(',').let { it[0].toInt() / 1e5 to it[1].toInt() / 1e5 } },
        forward.toIntOrNull(), backward.toIntOrNull(), oneWay == "1",
    )
}.toList()
