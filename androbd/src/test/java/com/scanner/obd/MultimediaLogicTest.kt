package com.scanner.obd

import com.scanner.obd.ui.DayGroup
import com.scanner.obd.ui.NavTarget
import com.scanner.obd.ui.VoiceCommand
import com.scanner.obd.ui.dayGroup
import com.scanner.obd.ui.matchesQuery
import com.scanner.obd.ui.parseVoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MultimediaLogicTest {
    @Test fun callByName() =
        assertEquals(VoiceCommand.Call("maria silva"), parseVoiceCommand("Ligar para Maria Silva"))

    @Test fun callVariants() {
        assertEquals(VoiceCommand.Call("joão"), parseVoiceCommand("liga pro João"))
        assertEquals(VoiceCommand.Call("ana"), parseVoiceCommand("ligue para a Ana"))
    }

    @Test fun navigateHomeAndWork() {
        assertEquals(VoiceCommand.Navigate("casa", NavTarget.ANY), parseVoiceCommand("navegar para casa"))
        assertEquals(VoiceCommand.Navigate("trabalho", NavTarget.WAZE), parseVoiceCommand("me leve para o trabalho no Waze"))
        assertEquals(VoiceCommand.Navigate("posto de gasolina", NavTarget.MAPS), parseVoiceCommand("ir para posto de gasolina no maps"))
    }

    @Test fun musicControls() {
        assertEquals(VoiceCommand.Play, parseVoiceCommand("tocar música"))
        assertEquals(VoiceCommand.Pause, parseVoiceCommand("pausar a música"))
        assertEquals(VoiceCommand.Next, parseVoiceCommand("próxima música"))
        assertEquals(VoiceCommand.Previous, parseVoiceCommand("música anterior"))
    }

    @Test fun openApp() =
        assertEquals(VoiceCommand.Open("youtube"), parseVoiceCommand("abrir o YouTube"))

    @Test fun unknownKeepsWhatWasSaid() =
        assertEquals(VoiceCommand.Unknown("que horas são em marte"), parseVoiceCommand("que horas são em marte"))

    @Test fun emptyCallIsUnknown() =
        assertEquals(VoiceCommand.Unknown("ligar para"), parseVoiceCommand("ligar para"))

    private fun at(y: Int, m: Int, d: Int, h: Int) =
        Calendar.getInstance().apply { clear(); set(y, m, d, h, 0) }.timeInMillis

    @Test fun callDays() {
        val now = at(2026, Calendar.DECEMBER, 27, 9)
        assertEquals(DayGroup.TODAY, dayGroup(at(2026, Calendar.DECEMBER, 27, 0), now))
        assertEquals(DayGroup.YESTERDAY, dayGroup(at(2026, Calendar.DECEMBER, 26, 23), now))
        assertEquals(DayGroup.OLDER, dayGroup(at(2026, Calendar.DECEMBER, 25, 23), now))
    }

    @Test fun yesterdayAcrossYears() =
        assertEquals(DayGroup.YESTERDAY, dayGroup(at(2026, Calendar.DECEMBER, 31, 20), at(2027, Calendar.JANUARY, 1, 8)))

    @Test fun searchIgnoresAccentsAndCase() {
        assertTrue(matchesQuery("João Conceição", "", "conceicao"))
        assertTrue(matchesQuery("Ana", "+55 (11) 98888-1234", "98888"))
        assertFalse(matchesQuery("Ana", "1199", "bruno"))
        assertTrue(matchesQuery("Ana", "1199", "  "))
    }
}
