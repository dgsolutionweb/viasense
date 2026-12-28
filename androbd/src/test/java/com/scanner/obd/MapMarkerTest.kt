package com.scanner.obd

import com.scanner.obd.ui.MapIcon
import com.scanner.obd.ui.MapIconColor
import org.junit.Assert.assertEquals
import org.junit.Test

class MapMarkerTest {
    @Test fun theBlueArrowIsStillTheDefault() {
        assertEquals(MapIcon.ARROW, MapIcon.fromName(null))
        assertEquals(MapIconColor.BLUE, MapIconColor.fromName(null))
    }

    @Test fun theSavedChoiceComesBack() {
        assertEquals(MapIcon.CAR, MapIcon.fromName("CAR"))
        assertEquals(MapIconColor.YELLOW, MapIconColor.fromName("YELLOW"))
    }

    @Test fun anUnknownSavedValueFallsBackToTheDefault() {
        assertEquals(MapIcon.ARROW, MapIcon.fromName("TRUCK"))
        assertEquals(MapIconColor.BLUE, MapIconColor.fromName(""))
    }
}
