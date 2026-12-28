package com.scanner.obd.ui

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A manoeuvre along the route; [startAt] is how many metres from the start it happens. */
data class RouteStep(val type: String, val modifier: String, val street: String, val exit: Int, val startAt: Double)

/** OSRM's public demonstration server: free and without a key, but with no promise of being up. */
fun routeUrl(points: List<Pair<Double, Double>>, heading: Float? = null): String =
    "https://router.project-osrm.org/route/v1/driving/" +
        points.joinToString(";") { (lat, lon) -> String.format(Locale.US, "%.6f,%.6f", lon, lat) } +
        "?alternatives=3&steps=true&overview=full&geometries=geojson" +
        // leave the way the car is already going, give or take 60°; the other points are free
        if (heading == null) "" else "&bearings=${heading.roundToInt().mod(360)},60" + ";".repeat(points.size - 1)

private val brazil = Locale.forLanguageTag("pt-BR")

fun distanceLabel(metres: Double): String = when {
    metres < 1000 -> "${metres.roundToInt()} m"
    metres < 100_000 -> String.format(brazil, "%.1f km", metres / 1000)
    else -> "${(metres / 1000).roundToInt()} km"
}

fun durationLabel(seconds: Double): String {
    val minutes = (seconds / 60).roundToInt()
    return if (minutes < 60) "$minutes min" else String.format(Locale.US, "%d h %02d min", minutes / 60, minutes % 60)
}

fun routeSummary(metres: Double, seconds: Double) = "${distanceLabel(metres)} · ${durationLabel(seconds)}"

/** Distinguishes the fastest route only when its displayed duration is strictly shorter; breaks ties by distance. */
fun routeKindLabel(
    seconds: Double,
    metres: Double,
    allRoutes: List<Pair<Double, Double>>,
    fallback: String = "Alternativa",
): String {
    if (allRoutes.isEmpty()) return fallback
    val bestMinutes = allRoutes.minOf { (it.first / 60).roundToInt() }
    val myMinutes = (seconds / 60).roundToInt()
    val tiedFastest = allRoutes.filter { (it.first / 60).roundToInt() == bestMinutes }
    return when {
        myMinutes == bestMinutes && tiedFastest.size == 1 -> "Mais rápida"
        myMinutes == bestMinutes && metres == tiedFastest.minOf { it.second } -> "Mais curta"
        else -> fallback
    }
}

private fun side(modifier: String) = when (modifier) {
    "left" -> "à esquerda"
    "right" -> "à direita"
    "slight left" -> "levemente à esquerda"
    "slight right" -> "levemente à direita"
    "sharp left" -> "fortemente à esquerda"
    "sharp right" -> "fortemente à direita"
    else -> ""
}

/** What the driver should do at a manoeuvre, in Portuguese. */
fun instruction(type: String, modifier: String, street: String, exit: Int): String {
    val into = if (street.isBlank()) "" else " na $street"
    val toward = if (street.isBlank()) "" else " para $street"
    val side = side(modifier)
    return when {
        type == "arrive" -> "Você chegou ao destino"
        type == "depart" -> if (street.isBlank()) "Siga a rota" else "Siga pela $street"
        type == "roundabout" || type == "rotary" ->
            if (exit > 0) "Na rotatória, pegue a ${exit}ª saída$toward" else "Entre na rotatória"
        modifier == "uturn" -> "Faça o retorno$into"
        type == "merge" -> "Entre na via$into"
        type == "on ramp" -> "Pegue o acesso ${side}$toward".replace("  ", " ")
        type == "off ramp" -> "Pegue a saída ${side}$toward".replace("  ", " ")
        type == "fork" -> "Na bifurcação, mantenha-se ${side}$toward"
        side.isEmpty() -> "Siga em frente$into"
        else -> "Vire $side$into"
    }
}

/** Position relative to a route: metres done along it and metres away from it. */
data class Fix(val travelled: Double, val offRoute: Double)

private const val METRES_PER_DEGREE = 111_195.0

class RouteProgress(private val points: List<Pair<Double, Double>>) {
    private val cos = cos(Math.toRadians(points.firstOrNull()?.first ?: 0.0))
    private val xs = points.map { it.second * METRES_PER_DEGREE * cos }
    private val ys = points.map { it.first * METRES_PER_DEGREE }
    private val starts = DoubleArray(points.size).also {
        for (i in 1 until points.size) it[i] = it[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
    }

    val length: Double get() = starts.lastOrNull() ?: 0.0

    /** The closest point of the route to the given position. */
    fun locate(lat: Double, lon: Double): Fix {
        val x = lon * METRES_PER_DEGREE * cos
        val y = lat * METRES_PER_DEGREE
        var best = Fix(0.0, Double.MAX_VALUE)
        for (i in 0 until points.size - 1) {
            val dx = xs[i + 1] - xs[i]
            val dy = ys[i + 1] - ys[i]
            val squared = dx * dx + dy * dy
            val t = if (squared == 0.0) 0.0 else (((x - xs[i]) * dx + (y - ys[i]) * dy) / squared).coerceIn(0.0, 1.0)
            val away = hypot(x - xs[i] - t * dx, y - ys[i] - t * dy)
            if (away < best.offRoute) best = Fix(starts[i] + t * (starts[i + 1] - starts[i]), away)
        }
        return best
    }

    /** Compass direction of the stretch nearest to the position, or null when it is not on the route. */
    fun headingAt(lat: Double, lon: Double, maxAway: Double = 30.0): Float? {
        val x = lon * METRES_PER_DEGREE * cos
        val y = lat * METRES_PER_DEGREE
        var closest = maxAway
        var heading: Float? = null
        for (i in 0 until points.size - 1) {
            val dx = xs[i + 1] - xs[i]
            val dy = ys[i + 1] - ys[i]
            val squared = dx * dx + dy * dy
            if (squared == 0.0) continue
            val t = (((x - xs[i]) * dx + (y - ys[i]) * dy) / squared).coerceIn(0.0, 1.0)
            val away = hypot(x - xs[i] - t * dx, y - ys[i] - t * dy)
            if (away <= closest) {
                closest = away
                heading = Math.toDegrees(atan2(dx, dy)).toFloat().mod(360f)
            }
        }
        return heading
    }
}

/** Index of the first manoeuvre still ahead, or null past the last one. */
fun nextStep(steps: List<RouteStep>, travelled: Double): Int? =
    steps.indices.firstOrNull { steps[it].type != "depart" && steps[it].startAt > travelled - 5 }
