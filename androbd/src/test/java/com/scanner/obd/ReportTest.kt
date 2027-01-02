package com.scanner.obd

import com.scanner.obd.ui.CockpitUiState
import com.scanner.obd.ui.DataSourceMode
import com.scanner.obd.ui.FuelMeter
import com.scanner.obd.ui.TripClock
import com.scanner.obd.ui.VehicleProfile
import com.scanner.obd.ui.averageConsumptionText
import com.scanner.obd.ui.drivingAdvice
import com.scanner.obd.ui.faultExplanation
import com.scanner.obd.ui.fuelPerHour
import com.scanner.obd.ui.instantConsumption
import com.scanner.obd.ui.instantConsumptionText
import com.scanner.obd.ui.protocolText
import com.scanner.obd.ui.reportTime
import com.scanner.obd.ui.stepDisplacement
import com.scanner.obd.ui.vehicleLine
import com.scanner.obd.ui.wrapText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReportTest {
    private val live = CockpitUiState(sourceMode = DataSourceMode.LIVE_OBD, isConnected = true)
    private val up = VehicleProfile(name = "Up TSI", displacementLiters = 1.0f)

    private fun TripClock.run(from: Int, vararg legs: Pair<Int, Boolean>): Int {
        var total = from
        legs.forEach { (seconds, moving) -> repeat(seconds) { total += tick(total, moving) } }
        return total
    }

    @Test fun waitingWithTheAppOpenIsNotPartOfTheTrip() =
        assertEquals(600, TripClock().run(0, 1800 to false, 600 to true, 1380 to false))

    @Test fun redLightsArePartOfTheTrip() =
        assertEquals(690, TripClock().run(0, 300 to true, 90 to false, 300 to true))

    @Test fun aLongStopInTheMiddleIsNot() =
        assertEquals(600, TripClock().run(0, 300 to true, 1200 to false, 300 to true))

    @Test fun theEngineSizeIsNeverGuessed() {
        assertEquals("Meu Carro · Flex (Misto)", vehicleLine(VehicleProfile()))
        assertEquals("Up TSI · 1,0 L · Flex (Misto)", vehicleLine(up))
        assertEquals(0f, instantConsumption(60, fuelPerHour(2000, null, 50.0, 30, VehicleProfile())))
    }

    @Test fun consumptionFollowsTheEngineSize() {
        val small = fuelPerHour(2000, null, 50.0, 30, up)!!
        val large = fuelPerHour(2000, null, 50.0, 30, up.copy(displacementLiters = 1.6f))!!
        assertEquals(1.6, large / small, 0.01)
        assertTrue("the air flow sensor needs no engine size", fuelPerHour(2000, 10.0, null, 30, VehicleProfile())!! > 0)
        assertNull(fuelPerHour(2000, null, null, 30, up))
    }

    @Test fun theAverageIsDistanceOverFuel() {
        val meter = FuelMeter()
        assertNull(meter.average)
        meter.add(100, 5.0, seconds = 3600.0) // 100 km with 5 L
        meter.add(20, 4.0, seconds = 3600.0) // 20 km with 4 L; the mean of 20 and 5 km/L would say 12.5
        assertEquals(120 / 9.0, meter.average!!, 0.001)
        meter.add(0, 1.0, seconds = 3600.0)
        assertEquals("idling burns fuel too", 12.0, meter.average!!, 0.001)
        meter.reset()
        assertNull(meter.average)
    }

    @Test fun misfireIsExplainedAndNotCalledSafe() {
        assertTrue(faultExplanation("P0302").contains("bobina"))
        assertEquals("Evite acelerar forte", drivingAdvice(listOf("P0302")))
        assertEquals("Verifique a causa", drivingAdvice(listOf("P0171", "U0100")))
        assertTrue("maker codes are not guessed", faultExplanation("P1302").contains("Informe a marca"))
    }

    @Test fun protocolWithoutTheAdapterJargon() {
        assertEquals("Automático", protocolText("AUTO,"))
        assertEquals("ISO 15765-4 (CAN 11/500)", protocolText("AUTO, ISO 15765-4 (CAN 11/500)"))
        assertEquals("", protocolText(""))
    }

    @Test fun standingStillThereIsNoInstantConsumption() {
        assertEquals(0f, instantConsumption(0, 1.0))
        assertEquals("—", instantConsumptionText(live.copy(speedKmh = 0, consumptionKmL = 1f)))
        assertEquals("8,4 km/L", instantConsumptionText(live.copy(speedKmh = 50, consumptionKmL = 8.4f)))
        assertEquals("—", averageConsumptionText(live.copy(avgConsumptionKmL = 12.0)))
        assertEquals("10,3 km/L", averageConsumptionText(live.copy(avgConsumptionKmL = 10.3, isAverageMeasured = true)))
    }

    @Test fun theTimeIsReadable() {
        val at = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 29, 16, 23, 32) }.time
        assertEquals("29/12/2026 às 16:23:32", reportTime(at))
    }

    @Test fun engineSizeSteps() {
        assertEquals(1.0f, stepDisplacement(null, 1))
        assertNull(stepDisplacement(null, -1))
        assertEquals(1.4f, stepDisplacement(1.3f, 1))
        assertNull(stepDisplacement(0.6f, -1))
        assertEquals(8.0f, stepDisplacement(8.0f, 1))
    }

    @Test fun explanationsAreWrappedInsteadOfCut() {
        val text = "Falha de ignição detectada no cilindro 1, veja vela e bobina"
        val lines = wrapText(text, 20f) { it.length.toFloat() }
        assertEquals(text, lines.joinToString(" "))
        assertTrue(lines.all { it.length <= 20 })
    }
}
