package com.scanner.obd

import com.scanner.obd.update.ReleaseMark
import com.scanner.obd.update.readableDate
import com.scanner.obd.update.releaseMark
import org.junit.Assert.assertEquals
import org.junit.Test

class ChangelogTest {
    @Test
    fun tellsNewReleasesFromTheInstalledOne() {
        // the changelog has no "v", the installed app has a capital one
        assertEquals(ReleaseMark.NEW, releaseMark("3.0.2-beta.10", "V3.0.2-beta.9"))
        assertEquals(ReleaseMark.INSTALLED, releaseMark("3.0.2-beta.9", "V3.0.2-beta.9"))
        assertEquals(ReleaseMark.OLDER, releaseMark("3.0.2-beta.8", "V3.0.2-beta.9"))
    }

    @Test
    fun datesReadInBrazilianOrder() = assertEquals("02/01/2027", readableDate("2027-01-02"))
}
