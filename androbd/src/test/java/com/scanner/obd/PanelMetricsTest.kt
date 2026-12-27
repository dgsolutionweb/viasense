package com.scanner.obd

import com.scanner.obd.ui.CockpitUiState
import com.scanner.obd.ui.DataSourceMode
import com.scanner.obd.ui.SensorReading
import com.scanner.obd.ui.estimateRangeKm
import com.scanner.obd.ui.panelMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanelMetricsTest {
    private val live = CockpitUiState(sourceMode = DataSourceMode.LIVE_OBD, isConnected = true, coolantC = 0, batteryV = 0f)
    private val fuel = SensorReading(pid = 0x2F, offset = 0, label = "Fuel Level Input", value = "50,0", unit = "%", number = 50.0)

    @Test fun rangeIsFuelInTankTimesConsumption() {
        assertEquals(250, estimateRangeKm(fuelPct = 50.0, tankLiters = 50, kmPerLiter = 10.0))
    }

    @Test fun noRangeWithoutEveryNumber() {
        assertNull(estimateRangeKm(null, 50, 10.0))
        assertNull(estimateRangeKm(50.0, 0, 10.0))
        assertNull(estimateRangeKm(50.0, 50, 0.0))
    }

    @Test fun sensorTheCarDoesNotReportShowsNoNumber() {
        assertEquals("--", panelMetric("coolant", live, tankLiters = 50).value)
        assertEquals("--", panelMetric("pid:5:0", live, tankLiters = 50).value)
    }

    @Test fun carSensorIsShownWithItsUnit() {
        val metric = panelMetric("pid:47:0", live.copy(sensors = listOf(fuel)), tankLiters = 50)
        assertEquals("Fuel Level Input", metric.label)
        assertEquals("50,0", metric.value)
        assertEquals("%", metric.unit)
    }

    @Test fun rangeWaitsForAMeasuredConsumption() {
        val state = live.copy(sensors = listOf(fuel), avgConsumptionKmL = 10.0)
        assertEquals("--", panelMetric("range", state, tankLiters = 50).value)
        assertEquals("250", panelMetric("range", state.copy(isAverageMeasured = true), tankLiters = 50).value)
    }
}

class TripCostMetricsTest {
    private val state = CockpitUiState(
        sourceMode = DataSourceMode.LIVE_OBD, isConnected = true, isAverageMeasured = true,
        avgConsumptionKmL = 10.0, tripDistanceKm = 50.0,
    )

    @Test fun fuelUsedAndCostFollowDistanceAndConsumption() {
        assertEquals("5,0", panelMetric("fuel_used", state, tankLiters = 50).value)
        assertEquals("30,00", panelMetric("trip_cost", state, tankLiters = 50, pricePerLiter = 6.0).value)
    }

    @Test fun powerNeedsTheAirFlowSensor() {
        assertEquals("--", panelMetric("power", state, tankLiters = 50).value)
        val maf = SensorReading(pid = 0x10, offset = 0, label = "MAF", value = "100", unit = "g/s", number = 100.0)
        assertEquals("130", panelMetric("power", state.copy(sensors = listOf(maf)), tankLiters = 50).value)
    }
}
