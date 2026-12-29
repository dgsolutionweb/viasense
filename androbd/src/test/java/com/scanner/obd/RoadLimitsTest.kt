package com.scanner.obd

import com.scanner.obd.ui.LimitFilter
import com.scanner.obd.ui.LimitMatch
import com.scanner.obd.ui.Road
import com.scanner.obd.ui.RoadCell
import com.scanner.obd.ui.decodeRoads
import com.scanner.obd.ui.encodeRoads
import com.scanner.obd.ui.limitAt
import com.scanner.obd.ui.parseMaxSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val LAT = -16.7
private const val LON = -49.25
private const val METRE = 1 / 111_195.0

/** A street going north, some metres east of the car. */
private fun north(limit: Int?, east: Double, oneWay: Boolean = false, back: Int? = limit) = Road(
    listOf(LAT - 200 * METRE to LON + east * METRE, LAT + 200 * METRE to LON + east * METRE), limit, back, oneWay,
)

private fun west(limit: Int?) = Road(listOf(LAT to LON + 200 * METRE, LAT to LON - 200 * METRE), limit, limit, false)

private fun at(vararg roads: Road, bearing: Double = 0.0) = limitAt(roads.toList(), LAT, LON, bearing)

class RoadLimitsTest {
    @Test
    fun readsLimits() {
        assertEquals(60, parseMaxSpeed("60"))
        assertEquals(60, parseMaxSpeed("60 km/h"))
        assertEquals(48, parseMaxSpeed("30 mph"))
        listOf(null, "", "none", "signals", "BR:urban", "60;40", "0", "999").forEach { assertNull(it, parseMaxSpeed(it)) }
    }

    @Test
    fun crossingStreetsDoNotCount() = assertEquals(LimitMatch.Known(60), at(north(60, 3.0), west(30)))

    @Test
    fun aStreetWithoutLimitDoesNotBorrowTheNextOne() = assertEquals(LimitMatch.Unknown, at(north(null, 2.0), north(80, 20.0)))

    @Test
    fun expressAndLocalLanesSideBySideAreUnclear() = assertEquals(LimitMatch.Unclear, at(north(90, 5.0), north(50, -7.0)))

    @Test
    fun sameLimitOnBothSidesIsClear() = assertEquals(LimitMatch.Known(50), at(north(50, 5.0), north(50, -7.0)))

    @Test
    fun usesTheDirectionOfTravel() {
        assertEquals(LimitMatch.Known(80), at(north(80, 2.0, back = 60)))
        assertEquals(LimitMatch.Known(60), at(north(80, 2.0, back = 60), bearing = 180.0))
        assertEquals(LimitMatch.Unknown, at(north(80, 2.0, oneWay = true), bearing = 180.0))
        assertEquals(LimitMatch.Known(80), at(north(80, 2.0, oneWay = true), bearing = 350.0))
    }

    @Test
    fun farStreetsDoNotCount() = assertEquals(LimitMatch.Unknown, at(north(60, 40.0)))

    @Test
    fun theSignIsSteady() {
        val filter = LimitFilter()
        assertNull(filter.next(LimitMatch.Known(60)))
        assertEquals(60, filter.next(LimitMatch.Known(60)))
        assertEquals("one odd fix", 60, filter.next(LimitMatch.Known(40)))
        assertEquals(60, filter.next(LimitMatch.Known(60)))
        assertEquals("a corner", 60, filter.next(LimitMatch.Unclear))
        repeat(5) { filter.next(LimitMatch.Unclear) }
        assertNull("not known for too long", filter.shown)
    }

    @Test
    fun streetsSurviveBeingSaved() {
        val back = decodeRoads(encodeRoads(listOf(north(60, 3.0, back = null), west(null))))
        assertEquals(2, back.size)
        assertEquals(60, back[0].forward)
        assertNull(back[0].backward)
        assertEquals(LAT, back[1].points[0].first, 1e-5)
        assertEquals(emptyList<Road>(), decodeRoads(""))
    }

    @Test
    fun cellsContainTheirPoint() {
        val cell = RoadCell.at(LAT - 0.003, LON - 0.003)
        assertEquals(cell, RoadCell.at(cell.south + 0.01, cell.west + 0.01))
    }
}
