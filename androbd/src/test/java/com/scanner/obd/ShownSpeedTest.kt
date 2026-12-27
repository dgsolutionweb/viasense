package com.scanner.obd

import com.scanner.obd.ui.CockpitUiState
import com.scanner.obd.ui.DataSourceMode
import com.scanner.obd.ui.shownSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShownSpeedTest {
    @Test fun withoutScannerItNeedsAGpsFix() {
        assertNull(CockpitUiState(speedKmh = 40).shownSpeed())
        assertEquals(40, CockpitUiState(speedKmh = 40, gpsReady = true).shownSpeed())
    }

    @Test fun withScannerItComesFromTheCarEvenWithoutGps() {
        val car = CockpitUiState(sourceMode = DataSourceMode.LIVE_OBD, speedKmh = 60, isConnected = true)
        assertEquals(60, car.shownSpeed())
        assertNull(car.copy(isConnected = false, gpsReady = true).shownSpeed())
    }
}
