package com.scanner.obd

import com.scanner.obd.ui.PerfGoal
import com.scanner.obd.ui.PerfRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerfRunTest {
    private fun run(goal: PerfGoal, vararg samples: Pair<Long, Double>): PerfRun =
        PerfRun(goal).also { run -> samples.forEach { run.sample(it.first, it.second) } }

    @Test fun zeroToHundredStartsAtTheLastStandstillSample() {
        assertEquals(5000L, run(PerfGoal.ZERO_TO_100, 0L to 0.0, 1000L to 0.0, 2000L to 20.0, 7000L to 120.0).resultMs)
    }

    @Test fun rollingRunInterpolatesBothEnds() {
        assertEquals(1083L, run(PerfGoal.FROM_80_TO_120, 0L to 60.0, 1000L to 90.0, 2000L to 130.0).resultMs)
    }

    @Test fun brakingCountsFromHundredDownToStandstill() {
        assertEquals(1500L, run(PerfGoal.BRAKE_100_TO_0, 0L to 110.0, 1000L to 90.0, 2000L to 0.0).resultMs)
    }

    @Test fun distanceRunAddsUpTheMetres() {
        assertEquals(10550L, run(PerfGoal.EIGHTH_MILE, 0L to 0.0, 1000L to 72.0, 11000L to 72.0).resultMs)
    }

    @Test fun joiningWhileAlreadyMovingDoesNotCount() {
        assertNull(run(PerfGoal.ZERO_TO_100, 0L to 50.0, 1000L to 120.0).resultMs)
    }

    @Test fun stoppingHalfwayStartsOver() {
        assertEquals(1000L, run(PerfGoal.ZERO_TO_100, 0L to 0.0, 1000L to 40.0, 2000L to 0.0, 3000L to 100.0).resultMs)
    }
}
