package com.scanner.obd

import com.scanner.obd.ui.HeadingFilter
import com.scanner.obd.ui.RouteProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadingFilterTest {
    private val filter = HeadingFilter()

    @Test fun nothingIsKnownBeforeTheCarMoves() {
        assertNull(filter.next(speed = 0f, bearing = 130f))
    }

    @Test fun standingStillKeepsTheLastGoodHeading() {
        assertEquals(90f, filter.next(10f, 90f)!!, 0.01f)
        assertEquals(90f, filter.next(0.4f, 250f)!!, 0.01f)
    }

    @Test fun aFixWithoutBearingDoesNotTurnTheMapNorth() {
        filter.next(10f, 90f)
        assertEquals(90f, filter.next(10f, null)!!, 0.01f)
        assertEquals(90f, filter.next(null, null)!!, 0.01f)
    }

    @Test fun smallTremblingIsIgnoredAlsoAcrossNorth() {
        filter.next(10f, 358f)
        assertEquals(358f, filter.next(10f, 2f)!!, 0.01f)
    }

    @Test fun aRealTurnIsFollowed() {
        filter.next(10f, 0f)
        assertEquals(40f, filter.next(8f, 40f)!!, 0.01f)
    }

    @Test fun onARouteTheArrowAlignsWithTheStreet() {
        assertEquals(90f, filter.next(10f, 104f, street = 90f)!!, 0.01f)
    }

    @Test fun leavingTheStreetIsNotHiddenByTheRoute() {
        assertEquals(180f, filter.next(10f, 180f, street = 90f)!!, 0.01f)
    }

    @Test fun routeGivesTheDirectionOfTheNearestStretch() {
        // north for about 1,1 km, then east
        val route = RouteProgress(listOf(-23.50 to -46.60, -23.49 to -46.60, -23.49 to -46.59))
        assertEquals(0f, route.headingAt(-23.495, -46.6001)!!, 0.5f)
        assertEquals(90f, route.headingAt(-23.4901, -46.595)!!, 0.5f)
        assertNull(route.headingAt(-23.495, -46.590))
    }
}
