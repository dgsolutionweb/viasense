package com.scanner.obd

import com.scanner.obd.service.LinkSupervisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkSupervisorTest {
    private val link = LinkSupervisor()

    @Test
    fun closingTheOldLinkDoesNotScheduleAReconnectOverTheNewOne() {
        val old = link.open()
        link.onConnected(old)
        // "Reconectar": the old link is torn down and its OFFLINE arrives after the new one opened
        link.close()
        val new = link.open()
        assertNull(link.onLost(old))
        assertTrue(link.onConnected(new))
        assertNull(link.onLost(old))
        assertTrue("the new link is untouched", link.isCurrent(new))
    }

    @Test
    fun oneDropReportedTwiceCountsAsOneAttempt() {
        val id = link.open()
        link.onConnected(id)
        assertEquals(3_000L, link.onLost(id))
        assertNull(link.onLost(id))
        assertEquals(6_000L, link.onLost(link.open()))
    }

    @Test
    fun givesUpAfterThreeFailedAttemptsUntilTheUserAsksAgain() {
        assertEquals(listOf(3_000L, 6_000L, 9_000L, null), List(4) { link.onLost(link.open()) })
        link.resetAttempts()
        assertEquals(3_000L, link.onLost(link.open()))
    }

    @Test
    fun aSuccessfulConnectionRestoresTheAttempts() {
        repeat(3) { link.onLost(link.open()) }
        val id = link.open()
        link.onConnected(id)
        assertEquals(3_000L, link.onLost(id))
    }

    @Test
    fun aClosedLinkCannotReportConnected() {
        val id = link.open()
        link.close()
        assertFalse(link.onConnected(id))
        assertNull(link.onLost(id))
    }

    @Test
    fun whileTheAppIsOpenItSlowsDownInsteadOfGivingUp() {
        repeat(3) { link.onLost(link.open(), persistent = true) }
        assertEquals(30_000L, link.onLost(link.open(), persistent = true))
        assertEquals(30_000L, link.onLost(link.open(), persistent = true))
        assertNull("the app was closed", link.onLost(link.open()))
    }
}
