package com.scanner.obd.ui

import java.util.Locale
import kotlin.math.roundToInt

/** One value the car reports, ready to be shown. */
data class SensorReading(
    val pid: Int,
    val offset: Int,
    val label: String,
    val value: String,
    val unit: String,
    val number: Double?,
) {
    val id get() = "pid:$pid:$offset"
}

/** What one of the panel boxes shows. [progress] fills the bar, 0 when there is no scale. */
data class PanelMetric(
    val id: String,
    val label: String,
    val value: String,
    val unit: String,
    val progress: Float = 0f,
)

val DEFAULT_PANEL_SLOTS = listOf("coolant", "battery", "load", "throttle")

private val APP_METRICS = listOf(
    "range", "coolant", "battery", "load", "throttle", "intake",
    "consumption", "avg_consumption", "fuel_used", "trip_cost", "co2", "power", "distance", "duration", "avg_speed", "max_speed",
)

private const val PID_LOAD = 0x04
private const val PID_COOLANT = 0x05
private const val PID_INTAKE = 0x0F
private const val PID_MAF = 0x10
private const val PID_THROTTLE = 0x11
private const val PID_FUEL_LEVEL = 0x2F

/** Kilometres left on the fuel in the tank, or null while any of the numbers is missing. */
fun estimateRangeKm(fuelPct: Double?, tankLiters: Int, kmPerLiter: Double): Int? {
    if (fuelPct == null || tankLiters <= 0 || kmPerLiter <= 0.0) return null
    return (fuelPct.coerceIn(0.0, 100.0) / 100.0 * tankLiters * kmPerLiter).roundToInt()
}

/** Grams of CO2 from burning one litre. */
private fun co2PerLiter(fuel: FuelType) = when (fuel) {
    FuelType.GASOLINE -> 2310.0
    FuelType.ETHANOL -> 1510.0
    FuelType.FLEX -> 1900.0
}

fun panelMetric(id: String, state: CockpitUiState, tankLiters: Int, pricePerLiter: Double = 0.0): PanelMetric {
    val demo = state.sourceMode == DataSourceMode.REALISTIC_DEMO
    val live = state.sourceMode == DataSourceMode.LIVE_OBD && state.isConnected

    // a number only shows when the car (or the demo) really produced it
    fun reported(pid: Int) = demo || (live && state.sensors.any { it.pid == pid })

    fun metric(label: String, value: String, unit: String, available: Boolean, progress: Float = 0f) =
        PanelMetric(id, label, if (available) value else "--", unit, if (available) progress.coerceIn(0f, 1f) else 0f)

    fun decimal(number: Double) = String.format(Locale.forLanguageTag("pt-BR"), "%.1f", number)

    val measured = demo || state.isAverageMeasured
    return when (id) {
        "coolant" -> metric("Arrefecimento", state.coolantC.toString(), "°C", reported(PID_COOLANT), state.coolantC / 120f)
        "battery" -> metric("Bateria", decimal(state.batteryV.toDouble()), "V", demo || (live && state.batteryV > 5f), (state.batteryV - 10f) / 6f)
        "load" -> metric("Carga Motor", state.engineLoadPct.toString(), "%", reported(PID_LOAD), state.engineLoadPct / 100f)
        "throttle" -> metric("Acelerador", state.throttlePct.toString(), "%", reported(PID_THROTTLE), state.throttlePct / 100f)
        "intake" -> metric("Ar de admissão", state.intakeAirC.toString(), "°C", reported(PID_INTAKE), state.intakeAirC / 80f)
        "consumption" -> metric("Consumo agora", decimal(state.consumptionKmL.toDouble()), "km/L", demo || (live && state.consumptionKmL > 0f))
        "avg_consumption" -> metric("Consumo médio", decimal(state.avgConsumptionKmL), "km/L", measured)
        "range" -> {
            val fuel = if (demo) 50.0 else state.sensors.firstOrNull { live && it.pid == PID_FUEL_LEVEL }?.number
            val km = if (measured) estimateRangeKm(fuel, tankLiters, state.avgConsumptionKmL) else null
            metric("Autonomia (estim.)", km.toString(), "km", km != null, ((fuel ?: 0.0) / 100.0).toFloat())
        }
        "fuel_used", "trip_cost", "co2" -> {
            val known = measured && state.avgConsumptionKmL > 0
            val liters = if (known) state.tripDistanceKm / state.avgConsumptionKmL else 0.0
            when (id) {
                "fuel_used" -> metric("Combustível usado", decimal(liters), "L", known)
                "trip_cost" -> metric(
                    "Custo da viagem",
                    String.format(Locale.forLanguageTag("pt-BR"), "%.2f", liters * pricePerLiter),
                    "R$",
                    known && pricePerLiter > 0,
                )
                else -> metric(
                    "CO₂ médio",
                    if (known) (co2PerLiter(state.vehicleProfile.fuelType) / state.avgConsumptionKmL).roundToInt().toString() else "",
                    "g/km",
                    known,
                )
            }
        }
        "power" -> {
            // rule of thumb for petrol and ethanol engines: about 1.3 hp for each g/s of air
            val air = state.sensors.firstOrNull { live && it.pid == PID_MAF }?.number
            metric("Potência (estim.)", ((air ?: 0.0) * 1.3).roundToInt().toString(), "cv", air != null)
        }
        "distance" -> metric("Distância", decimal(state.tripDistanceKm), "km", true)
        "duration" -> metric("Tempo de viagem", (state.tripDurationSec / 60).toString(), "min", true)
        "avg_speed" -> metric("Vel. média", state.avgSpeedKmh.toString(), "km/h", true)
        "max_speed" -> metric("Vel. máxima", state.maxSpeedKmh.toString(), "km/h", true)
        else -> {
            val sensor = state.sensors.firstOrNull { it.id == id }
            val percent = sensor?.number?.takeIf { sensor.unit == "%" }
            metric(sensor?.label ?: "Sem leitura", sensor?.value.orEmpty(), sensor?.unit.orEmpty(), live && sensor != null, ((percent ?: 0.0) / 100.0).toFloat())
        }
    }
}

/** Everything a box can show: the app's own values first, then whatever this car reports. */
fun panelOptions(state: CockpitUiState, tankLiters: Int, pricePerLiter: Double): List<PanelMetric> =
    (APP_METRICS + state.sensors.map { it.id }).map { panelMetric(it, state, tankLiters, pricePerLiter) }
