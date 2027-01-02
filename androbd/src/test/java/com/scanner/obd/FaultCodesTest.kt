package com.scanner.obd

import com.fr3ts0n.ecu.EcuCodeItem
import com.fr3ts0n.ecu.ObdCodeList
import com.scanner.obd.ui.CarMake
import com.scanner.obd.ui.DtcEntry
import com.scanner.obd.ui.DtcSeverity
import com.scanner.obd.ui.drivingAdvice
import com.scanner.obd.ui.faultExplanation
import com.scanner.obd.ui.faultSearch
import com.scanner.obd.ui.forMake
import com.scanner.obd.ui.isMakerCode
import com.scanner.obd.ui.makerTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class FaultCodesTest {
    private val withList = listOf(CarMake.VOLKSWAGEN, CarMake.CHEVROLET, CarMake.FORD, CarMake.HONDA, CarMake.TOYOTA, CarMake.NISSAN)
    private val entry = DtcEntry("P1336", "como veio", "como veio", DtcSeverity.WARNING)

    @Test fun theSameCodeMeansAnotherThingInAnotherBrand() {
        assertNotEquals(makerTitle("P1336", CarMake.VOLKSWAGEN), makerTitle("P1336", CarMake.CHEVROLET))
        assertEquals("Alimentação direta da bateria (linha 30): tensão baixa", makerTitle("p1602 ", CarMake.VOLKSWAGEN))
        withList.forEach { assertTrue("$it", faultExplanation(firstCode(it), it).contains("Confirme com o mecânico")) }
    }

    private fun firstCode(make: CarMake) = (0x1000..0x1FFF).map { "P%04X".format(it) }.first { makerTitle(it, make) != null }

    @Test fun whatWeDoNotKnowIsSaid() {
        assertNull(makerTitle("P1336", CarMake.FIAT))
        assertNull(makerTitle("P1336", null))
        assertTrue(faultExplanation("P1336", CarMake.FIAT).contains("sem significado na nossa lista"))
        assertEquals("Código próprio da marca", entry.forMake(CarMake.FIAT).title)
        assertTrue(faultExplanation("C0040").startsWith("Ainda não"))
        assertTrue(faultExplanation("lixo").startsWith("Ainda não"))
    }

    @Test fun standardCodesDoNotDependOnTheBrand() {
        val standard = entry.copy(code = "P0340")
        assertEquals(standard, standard.forMake(CarMake.FORD))
        assertEquals(faultExplanation("P0340"), faultExplanation("P0340", CarMake.FIAT))
        listOf("P1000", "P3000", "P33FF", "B1000", "C2000", "U1123").forEach { assertTrue(it, isMakerCode(it)) }
        listOf("P0300", "P2187", "P3400", "B0001", "U0100", "", "P13").forEach { assertFalse(it, isMakerCode(it)) }
    }

    @Test fun eachFamilySpeaksOfItsOwnPart() {
        mapOf(
            "P0016" to "sincronismo", "P0135" to "aquecimento", "P0087" to "pressão do combustível", "P0299" to "Pressão do turbo abaixo",
            "P0335" to "virabrequim", "P0340" to "comando de válvulas", "P0351" to "bobina", "P0420" to "catalisador", "P0443" to "purga",
            "P0524" to "desligue o motor", "P0562" to "bateria", "P0741" to "conversor", "P2135" to "acelerador", "P2187" to "Excesso de ar",
            "P2188" to "Combustível demais", "P2302" to "bobina", "P0A80" to "alta tensão", "P0169" to "etanol", "U0100" to "central do motor", "U0121" to "ABS",
        ).forEach { (code, word) -> assertTrue("$code: ${faultExplanation(code)}", faultExplanation(code).contains(word)) }
    }

    @Test fun urgentCodesComeFirst() {
        assertTrue(drivingAdvice(listOf("P0302", "P0524")).contains("óleo"))
        assertEquals("Pare e deixe o motor esfriar", drivingAdvice(listOf("P0217")))
    }

    @Test fun theSearchHasOnlyTheCodeAndTheBrand() {
        assertEquals("código de falha P1336 Fiat", faultSearch("P1336", CarMake.FIAT))
        assertEquals("código de falha P0171", faultSearch("P0171", null))
        assertEquals("código de falha P0171", faultSearch("P0171", CarMake.OTHER))
    }

    @Test fun camshaftIsNotCalledCrankshaft() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pt-BR"))
            val title = ObdCodeList().get(0x0340).get(EcuCodeItem.FID_DESCRIPT).toString()
            assertTrue(title, title.contains("Comando de Válvulas") && !title.contains("Virabrequim"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun howMuchOfTheStandardListIsExplained() {
        val known = (0x0000..0x3FFF).filter { it < 0x1000 || it in 0x2000..0x2FFF }.map { "P%04X".format(it) }
            .filter { !faultExplanation(it).startsWith("Ainda não") }
        assertTrue("${known.size}", known.size > 1500)
    }
}
