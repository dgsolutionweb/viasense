package com.scanner.obd

import com.fr3ts0n.ecu.EcuDataPv
import com.fr3ts0n.ecu.prot.obd.ElmProt
import com.fr3ts0n.ecu.prot.obd.ObdProt
import com.fr3ts0n.prot.TelegramWriter
import com.scanner.obd.service.ObdSession
import com.scanner.obd.ui.CockpitUiState
import com.scanner.obd.ui.DataSourceMode
import com.scanner.obd.ui.ReadinessMonitor
import com.scanner.obd.ui.confirmedNoFaults
import com.scanner.obd.ui.readinessFrom
import com.scanner.obd.ui.scannerTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.beans.PropertyChangeListener

/** A scripted ELM327 v2.1 plugged into the real AndrOBD protocol code. */
private class FakeElm(val elm: ElmProt) : TelegramWriter {
    val sent = mutableListOf<String>()
    private val pending = ArrayDeque<String>()
    private val statuses = ArrayDeque<Pair<ElmProt.STAT?, ElmProt.STAT>>()
    private var headers = false

    /** reply to PID 01 01: bytes A B C D */
    var monitors = "00076504"
    var answersTroubleCodes = true
    var ignitionOffOnce = false

    init {
        elm.addTelegramWriter(this)
        elm.addPropertyChangeListener(PropertyChangeListener {
            if (it.propertyName == ElmProt.PROP_STATUS) statuses.addLast(it.oldValue as? ElmProt.STAT to it.newValue as ElmProt.STAT)
        })
    }

    override fun writeTelegram(buffer: CharArray): Int {
        val cmd = String(buffer)
        sent += cmd
        pending.addLast(cmd)
        return buffer.size
    }

    override fun writeTelegram(buffer: CharArray, type: Int, id: Any?): Int = writeTelegram(buffer)

    private fun reply(cmd: String): String = when {
        cmd == "ATZ" || cmd == "ATI" -> "ELM327 v2.1"
        cmd == "ATRV" -> "12.5V"
        cmd == "ATDP" -> "ISO15765-4(CAN11/500)"
        cmd == "ATH1" -> "OK".also { headers = true }
        cmd == "ATH0" -> "OK".also { headers = false }
        cmd.startsWith("AT") -> "OK"
        cmd == "0100" && ignitionOffOnce -> "UNABLETOCONNECT".also { ignitionOffOnce = false }
        cmd == "0100" -> if (headers) "7E8064100BE1FA813" else "4100BE1FA813"
        cmd == "0101" -> "4101$monitors"
        cmd == "0120" -> "412000000000"
        cmd == "010C" -> "410C1AF8"
        cmd.startsWith("01") -> "41${cmd.substring(2, 4)}5A00"
        cmd == "03" -> if (answersTroubleCodes) "4300" else "NODATA"
        else -> "NODATA"
    }

    fun dropLink() = pending.clear()

    /** Exchange messages, delivering status changes after each one like the service's Handler. */
    fun run(steps: Int = 200) {
        repeat(steps) {
            val cmd = pending.removeFirstOrNull() ?: return
            elm.handleTelegram(reply(cmd).toCharArray())
            elm.handleTelegram(">".toCharArray())
            while (statuses.isNotEmpty()) statuses.removeFirst().let { (old, new) -> ObdSession.onStatusChanged(elm, old, new) }
        }
    }
}

private fun values(): Map<String, Any?> = ObdProt.PidPvs.values.filterIsInstance<EcuDataPv>().associate {
    it.get(EcuDataPv.FID_MNEMONIC).toString() to it.get(EcuDataPv.FID_VALUE)
}

private val rpm get() = (values()["engine_speed"] as? Number)?.toInt()

private val waiting = listOf("Catalisador", "Sensor O2", "Ignição", "Evaporativo")
    .map { ReadinessMonitor(it, ok = false, statusLabel = "Aguardando") }

class ObdSessionTest {
    private lateinit var elm: ElmProt
    private lateinit var car: FakeElm

    @Before
    fun plugIn() {
        ElmProt.cloneCompatMode = false
        elm = ElmProt()
        elm.reset()
        car = FakeElm(elm)
    }

    private fun connect() {
        ObdSession.onConnected(elm)
        car.run()
    }

    private fun labels() = readinessFrom(values(), waiting).associate { it.name to it.statusLabel }

    @Test
    fun connectingResetsAndConfiguresTheAdapterThenReads() {
        connect()
        assertEquals("ATZ", car.sent.first())
        assertTrue("echo off", "ATE0" in car.sent)
        assertTrue("live data is polled", "010C" in car.sent)
        assertEquals(1726, rpm)
    }

    @Test
    fun reconnectingReadsDataAgain() {
        connect()
        elm.goToSleep()
        car.run()
        car.sent.clear()
        connect()
        assertEquals("ATZ", car.sent.first())
        assertTrue("supported PIDs asked again", "0100" in car.sent)
        assertTrue("live data is polled again", "010C" in car.sent)
    }

    @Test
    fun reconnectingWorksAfterTheLastAnswerWasNoData() {
        connect()
        // the link drops right after the car said it had nothing for a request
        elm.handleTelegram("NODATA".toCharArray())
        car.dropLink()
        car.sent.clear()
        connect()
        assertTrue("the ECU is queried again", "0100" in car.sent)
        assertEquals(1726, rpm)
    }

    @Test
    fun supportedAndCompleteMonitorsAreOk() {
        connect()
        assertEquals(
            mapOf("Catalisador" to "OK", "Sensor O2" to "OK", "Ignição" to "OK", "Evaporativo" to "Pendente"),
            labels(),
        )
    }

    @Test
    fun unsupportedMonitorsAreNotReportedAsOk() {
        car.monitors = "00000000"
        connect()
        assertEquals(waiting.map { it.name }.associateWith { "Não suportado" }, labels())
        assertFalse(readinessFrom(values(), waiting).any { it.ok })
    }

    @Test
    fun aScanCountsOnlyWhenTheEcuAnswers() {
        connect()
        elm.setService(ObdProt.OBD_SVC_READ_CODES)
        assertFalse("request sent, no answer yet", elm.isStoredCodesAnswered)
        car.run()
        assertTrue("ECU said zero codes", elm.isStoredCodesAnswered)
        assertTrue(ObdProt.tCodes.isNotEmpty())

        elm.setService(ObdProt.OBD_SVC_DATA)
        car.run()
        car.answersTroubleCodes = false
        elm.setService(ObdProt.OBD_SVC_READ_CODES)
        car.run()
        assertFalse("ECU did not answer", elm.isStoredCodesAnswered)
    }

    @Test
    fun dataStartsWhenTheEcuOnlyAnswersTheSecondTime() {
        car.ignitionOffOnce = true
        connect()
        assertEquals(1726, rpm)
    }

    @Test
    fun theAdapterIsInitializedExactlyOnce() {
        connect()
        assertEquals(1, car.sent.count { it == "ATE0" })
        assertFalse("ATI restarts initialization", "ATI" in car.sent)
        assertEquals("ELM327 v2.1", ElmProt.lastAdapterInfo)
    }

    @Test
    fun scannerDoesNotSayOkBeforeReading() {
        val state = CockpitUiState(sourceMode = DataSourceMode.LIVE_OBD)
        assertEquals("Códigos ainda não lidos", scannerTitle(state))
        assertFalse(confirmedNoFaults(state))
        assertEquals("Sistema OK · Sem Falhas", scannerTitle(state.copy(dtcsRead = true)))
    }
}
