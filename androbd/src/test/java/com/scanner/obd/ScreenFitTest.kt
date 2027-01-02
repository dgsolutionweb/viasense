package com.scanner.obd

import com.scanner.obd.ui.ScreenFit
import com.scanner.obd.ui.screenFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenFitTest {
    @Test fun aPhoneLyingDownIsLeftAsItWas() {
        assertEquals(ScreenFit(), screenFit(800f, 360f))
        assertEquals(ScreenFit(), screenFit(960f, 432f))
    }

    @Test fun narrowWindowsKeepTheCompanionLayout() {
        assertEquals(ScreenFit(), screenFit(400f, 800f))
        assertEquals(ScreenFit(), screenFit(300f, 170f))
    }

    @Test fun aTabletLyingDownGrowsButKeepsRoomForEverything() {
        for ((width, height) in listOf(1280f to 800f, 960f to 600f, 1024f to 768f, 1366f to 1024f)) {
            val fit = screenFit(width, height)
            assertFalse(fit.stacked)
            assertTrue(fit.scale in 1f..1.4f)
            assertTrue(width / fit.scale >= 839.9f)
            assertTrue(height / fit.scale >= 479.9f)
        }
    }

    @Test fun aTabletStandingUpIsStacked() {
        for ((width, height) in listOf(800f to 1280f, 600f to 960f, 640f to 800f, 768f to 1024f)) {
            val fit = screenFit(width, height)
            assertTrue(fit.stacked)
            assertTrue(width / fit.scale >= 590f)
        }
    }
}
