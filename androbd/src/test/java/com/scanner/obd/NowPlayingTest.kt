package com.scanner.obd

import com.scanner.obd.ui.PlayingFrom
import com.scanner.obd.ui.cleanWebTitle
import com.scanner.obd.ui.pickNowPlaying
import org.junit.Assert.assertEquals
import org.junit.Test

class NowPlayingTest {
    private fun pick(
        ownTrack: Boolean = false,
        ownPlaying: Boolean = false,
        webTrack: Boolean = false,
        webPlaying: Boolean = false,
        otherPlaying: Boolean = false,
    ) = pickNowPlaying(ownTrack, ownPlaying, webTrack, webPlaying, otherPlaying)

    @Test
    fun whatIsSoundingWins() {
        assertEquals(PlayingFrom.OWN, pick(ownTrack = true, ownPlaying = true, webTrack = true))
        assertEquals(PlayingFrom.WEB, pick(ownTrack = true, webTrack = true, webPlaying = true))
        assertEquals(PlayingFrom.OTHER_APP, pick(ownTrack = true, webTrack = true, otherPlaying = true))
    }

    @Test
    fun whenAllIsPausedOurOwnTrackStaysOnScreen() {
        assertEquals(PlayingFrom.OWN, pick(ownTrack = true, webTrack = true))
        assertEquals(PlayingFrom.WEB, pick(webTrack = true))
        assertEquals(PlayingFrom.OTHER_APP, pick())
    }

    @Test
    fun siteNameIsNotPartOfTheTitle() {
        assertEquals("Evidências", cleanWebTitle("Evidências - YouTube"))
        assertEquals("Evidências", cleanWebTitle("(3) Evidências - YouTube Music"))
        assertEquals("Evidências • Chitãozinho", cleanWebTitle("Evidências • Chitãozinho"))
        assertEquals("", cleanWebTitle("YouTube"))
    }
}
