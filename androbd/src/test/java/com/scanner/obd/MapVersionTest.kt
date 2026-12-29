package com.scanner.obd

import com.scanner.obd.ui.dayAndTime
import com.scanner.obd.ui.mapVersion
import com.scanner.obd.ui.withStableTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MapVersionTest {
    private val description = """{"tiles":["https://tiles.openfreemap.org/planet/20261227_080001_pt/{z}/{x}/{y}.pbf"],"maxzoom":14}"""

    @Test
    fun savedTilesKeepTheirAddressWhenTheMapIsUpdated() {
        assertEquals("20261227_080001_pt", mapVersion(description))
        val next = description.replace("20261227", "20270103")
        assertEquals(withStableTiles(description), withStableTiles(next))
        assertTrue(withStableTiles(next).contains("/planet/viasense/{z}/{x}/{y}.pbf"))
    }

    @Test
    fun anUnknownDescriptionIsLeftAlone() {
        assertNull(mapVersion("{}"))
        assertEquals("{}", withStableTiles("{}"))
    }

    @Test
    fun saysWhichDayItWas() {
        fun at(day: Int, hour: Int) = Calendar.getInstance().apply { clear(); set(2027, Calendar.JANUARY, day, hour, 5) }.timeInMillis
        val now = at(1, 9)
        assertEquals("Hoje · 08:05", dayAndTime(at(1, 8), now))
        assertEquals("the year changed", "Ontem · 23:05", dayAndTime(at(0, 23), now))
        assertEquals("30/12 · 14:05", dayAndTime(at(-1, 14), now))
    }
}
