package com.scanner.obd.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PT = Locale.forLanguageTag("pt-BR")

private fun decimal(number: Double) = String.format(PT, "%.1f", number)

/**
 * Seconds of a trip. It begins with the first movement and ends with the last one: a stop only counts
 * once the car moves again, and only when it was as short as a red light or a queue.
 */
class TripClock {
    private var stopped = 0

    /** Call once per second. Returns how many seconds to add to the [elapsed] ones. */
    fun tick(elapsed: Int, moving: Boolean): Int {
        if (!moving) {
            if (elapsed > 0) stopped++
            return 0
        }
        val pause = if (elapsed > 0 && stopped <= LONGEST_PAUSE) stopped else 0
        stopped = 0
        return pause + 1
    }

    private companion object {
        const val LONGEST_PAUSE = 5 * 60
    }
}

/** Litres per hour, from the air the engine takes in; null when it cannot be worked out. */
fun fuelPerHour(rpm: Int, maf: Double?, mapKpa: Double?, intakeC: Int, profile: VehicleProfile): Double? {
    val litres = profile.displacementLiters
    val air = when {
        maf != null && maf > 0.2 -> maf
        litres != null && mapKpa != null && mapKpa > 10.0 && rpm > 400 ->
            (rpm * mapKpa) / (intakeC + 273.15) / 120.0 * 0.80 * litres * (28.97 / 8.314)
        else -> return null
    }
    return (air * 3600.0 / (profile.fuelType.afr * profile.fuelType.densityGPerL)).takeIf { it > 0.1 }
}

/** km/L at this instant; 0 while standing still, when it does not exist. */
fun instantConsumption(speed: Int, litresPerHour: Double?): Float =
    if (speed <= 1 || litresPerHour == null) 0f else (speed / litresPerHour).toFloat().coerceIn(1.0f, 35.0f)

/** Average of the trip: kilometres over litres, with what is burnt while idling. */
class FuelMeter {
    private var km = 0.0
    private var litres = 0.0

    fun add(speed: Int, litresPerHour: Double?, seconds: Double) {
        if (litresPerHour == null) return
        km += speed * seconds / 3600.0
        litres += litresPerHour * seconds / 3600.0
    }

    /** null until there is enough road to say something */
    val average: Double? get() = if (km >= 0.3 && litres > 0) km / litres else null

    fun reset() {
        km = 0.0
        litres = 0.0
    }
}

fun reportTime(at: Date): String =
    "${SimpleDateFormat("dd/MM/yyyy", PT).format(at)} às ${SimpleDateFormat("HH:mm:ss", PT).format(at)}"

fun vehicleLine(profile: VehicleProfile): String =
    listOfNotNull(profile.name, profile.displacementLiters?.let { "${decimal(it.toDouble())} L" }, profile.fuelType.label).joinToString(" · ")

/** "8,4 km/L", or a dash when the car is not moving or the number is not known. */
fun instantConsumptionText(state: CockpitUiState): String =
    if (state.speedKmh > 1 && state.consumptionKmL > 0f) "${decimal(state.consumptionKmL.toDouble())} km/L" else "—"

fun averageConsumptionText(state: CockpitUiState): String {
    val known = state.sourceMode == DataSourceMode.REALISTIC_DEMO || state.isAverageMeasured
    return if (known && state.avgConsumptionKmL > 0) "${decimal(state.avgConsumptionKmL)} km/L" else "—"
}

/** Breaks a text in lines that fit, measuring with [width]. */
fun wrapText(text: String, max: Float, width: (String) -> Float): List<String> {
    val lines = mutableListOf("")
    text.split(' ').forEach { word ->
        val longer = if (lines.last().isEmpty()) word else "${lines.last()} $word"
        if (width(longer) <= max || lines.last().isEmpty()) lines[lines.lastIndex] = longer else lines += word
    }
    return lines
}

/** Writes down an A4 page, and goes on to the next one when it is full. */
class ReportPages(private val doc: PdfDocument) {
    private var number = 0
    private var page: PdfDocument.Page? = null
    private var y = 0f

    private fun canvas(space: Float): Canvas {
        if (page == null || y + space > 806f) {
            page?.let(doc::finishPage)
            page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
            y = 36f
        }
        return page!!.canvas
    }

    fun gap(height: Float) {
        y += height
    }

    fun text(text: String, paint: Paint, indent: Float = 0f) {
        val step = paint.textSize * 1.4f
        wrapText(text, 523f - indent, paint::measureText).forEach { line ->
            val canvas = canvas(step)
            y += step
            canvas.drawText(line, 36f + indent, y, paint)
        }
    }

    fun finish() {
        page?.let(doc::finishPage)
        page = null
    }
}
