package com.scanner.obd

import com.scanner.obd.ui.RouteProgress
import com.scanner.obd.ui.RouteStep
import com.scanner.obd.ui.instruction
import com.scanner.obd.ui.nextStep
import com.scanner.obd.ui.routeKindLabel
import com.scanner.obd.ui.routeSummary
import com.scanner.obd.ui.routeUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripLogicTest {
    @Test fun routeGoesThroughEveryStopLongitudeFirst() {
        assertEquals(
            "https://router.project-osrm.org/route/v1/driving/-46.600000,-23.500000;-46.700000,-23.600000;-46.800000,-23.700000" +
                "?alternatives=3&steps=true&overview=full&geometries=geojson",
            routeUrl(listOf(-23.5 to -46.6, -23.6 to -46.7, -23.7 to -46.8)),
        )
    }

    @Test fun aMovingCarMustLeaveInTheDirectionItIsHeading() {
        val points = listOf(-23.5 to -46.6, -23.6 to -46.7, -23.7 to -46.8)
        assertEquals("&bearings=270,60;;", routeUrl(points, heading = 270f).substringAfter("geometries=geojson"))
    }

    @Test fun summaryShowsKilometresAndTime() {
        assertEquals("12,3 km · 18 min", routeSummary(12_300.0, 1_080.0))
        assertEquals("850 m · 2 min", routeSummary(850.0, 100.0))
        assertEquals("240 km · 3 h 05 min", routeSummary(240_000.0, 11_100.0))
    }

    @Test fun instructionsAreInPortuguese() {
        assertEquals("Vire à direita na Rua A", instruction("turn", "right", "Rua A", 0))
        assertEquals("Na rotatória, pegue a 2ª saída para Rua B", instruction("roundabout", "right", "Rua B", 2))
        assertEquals("Siga em frente", instruction("new name", "straight", "", 0))
        assertEquals("Você chegou ao destino", instruction("arrive", "left", "", 0))
    }

    // about 1,1 km due north along a meridian
    private val line = RouteProgress(listOf(0.0 to 0.0, 0.005 to 0.0, 0.01 to 0.0))

    @Test fun progressMeasuresDistanceAlongAndBesideTheRoute() {
        val fix = line.locate(0.0025, 0.0009)
        assertEquals(278.0, fix.travelled, 2.0)
        assertEquals(100.0, fix.offRoute, 2.0)
        assertEquals(1112.0, line.length, 2.0)
    }

    @Test fun theNextStepIsTheOneStillAhead() {
        val steps = listOf(
            RouteStep("depart", "", "Rua A", 0, startAt = 0.0),
            RouteStep("turn", "left", "Rua B", 0, startAt = 500.0),
            RouteStep("arrive", "", "", 0, startAt = 1112.0),
        )
        assertEquals(1, nextStep(steps, 278.0))
        assertEquals(2, nextStep(steps, 510.0))
        assertNull(nextStep(steps, 1200.0))
    }

    @Test fun tiedDurationRoutesHighlightTheShorterOneInsteadOfFastest() {
        val routes = listOf(4_675.0 to 81_300.0, 4_695.0 to 74_700.0)
        assertEquals("Alternativa", routeKindLabel(4_675.0, 81_300.0, routes))
        assertEquals("Mais curta", routeKindLabel(4_695.0, 74_700.0, routes))

        val distinct = listOf(4_200.0 to 81_300.0, 4_680.0 to 74_700.0)
        assertEquals("Mais rápida", routeKindLabel(4_200.0, 81_300.0, distinct))
        assertEquals("Alternativa", routeKindLabel(4_680.0, 74_700.0, distinct))
    }
}
