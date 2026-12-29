package com.scanner.obd

import com.scanner.obd.update.isNewerVersion
import com.scanner.obd.update.readableVersion
import com.scanner.obd.update.tagFromReleaseUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun comparesNumbersNotText() {
        assertTrue(isNewerVersion("v3.0.2-beta.10", "V3.0.2-beta.9"))
        assertTrue(isNewerVersion("v3.0.10-beta.1", "V3.0.9-beta.4"))
        assertTrue(isNewerVersion("v4.0.0-beta.1", "V3.9.9"))
    }

    @Test
    fun sameOrOlderIsNotAnUpdate() {
        assertFalse(isNewerVersion("v3.0.2-beta.3", "V3.0.2-beta.3"))
        assertFalse(isNewerVersion("v3.0.2-beta.2", "V3.0.2-beta.3"))
        assertFalse(isNewerVersion("v3.0.1", "V3.0.2-beta.1"))
    }

    @Test
    fun theFinalVersionComesAfterItsBetas() {
        assertTrue(isNewerVersion("v3.0.2", "V3.0.2-beta.40"))
        assertFalse(isNewerVersion("v3.0.2-beta.41", "V3.0.2"))
    }

    @Test
    fun unreadableVersionsAreNeverOffered() {
        assertFalse(isNewerVersion("nightly", "V3.0.2-beta.1"))
        assertFalse(isNewerVersion("v3.0.99999999999", "V3.0.2-beta.1"))
    }

    @Test
    fun readsTheTagFromTheRedirect() {
        val base = "https://github.com/dgsolutionweb/viasense/releases"
        assertEquals("v3.0.2-beta.3", tagFromReleaseUrl("$base/tag/v3.0.2-beta.3"))
        assertNull(tagFromReleaseUrl(base))
        assertNull(tagFromReleaseUrl("$base/tag/../../evil"))
        assertNull(tagFromReleaseUrl(null))
    }

    @Test
    fun showsTheVersionAsPeopleReadIt() = assertEquals("3.0.2 beta 3", readableVersion("V3.0.2-beta.3"))
}
