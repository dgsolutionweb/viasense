package com.scanner.obd

import com.scanner.obd.ui.AppLook
import com.scanner.obd.ui.CarPaint
import com.scanner.obd.ui.FaultArea
import com.scanner.obd.ui.RouteStep
import com.scanner.obd.ui.faultArea
import com.scanner.obd.ui.stepAfter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ElectricLookTest {
    @Test
    fun lightsTheEngineOnlyForFuelAirAndIgnitionCodes() {
        assertEquals(FaultArea.ENGINE, faultArea("P0171"))
        assertEquals(FaultArea.ENGINE, faultArea(" p0302 "))
        assertEquals(FaultArea.WHEELS, faultArea("C0035"))
    }

    @Test
    fun lightsNothingWhenTheCodeDoesNotNameAPlace() {
        // catalyst, transmission, maker-specific, body and network
        listOf("P0420", "P0700", "P1171", "C1234", "B0001", "U0100", "").forEach {
            assertEquals(it, FaultArea.NONE, faultArea(it))
        }
    }

    @Test
    fun findsTheManoeuvreAfterTheNextOne() {
        val first = RouteStep("turn", "right", "Rua A", 0, 100.0)
        val second = RouteStep("turn", "left", "Rua B", 0, 1200.0)
        assertEquals(second to 1100.0, stepAfter(listOf(first, second), first))
        assertNull(stepAfter(listOf(first, second), second))
        assertNull(stepAfter(listOf(first), null))
        assertNull(stepAfter(listOf(first), second))
    }

    @Test
    fun unknownSavedNamesFallBackToTheCurrentLook() {
        assertEquals(AppLook.CLASSIC, AppLook.fromName(null))
        assertEquals(AppLook.CLASSIC, AppLook.fromName("SOMETHING"))
        assertEquals(AppLook.ELECTRIC, AppLook.fromName("ELECTRIC"))
        assertEquals(CarPaint.SILVER, CarPaint.fromName("SOMETHING"))
    }
}
