package com.scanner.obd.service

import com.fr3ts0n.ecu.prot.obd.ElmProt
import com.fr3ts0n.ecu.prot.obd.ObdProt

/** What the cockpit asks the ELM327 to do over the life of a connection. */
object ObdSession {
    /** Reset the adapter; this clears old data and starts its initialization. */
    fun onConnected(elm: ElmProt) {
        elm.reset()
    }

    /** Start live data once the adapter is ready. */
    fun onStatusChanged(elm: ElmProt, old: ElmProt.STAT?, new: ElmProt.STAT) {
        if (elm.service != ObdProt.OBD_SVC_NONE) return
        val detected = new == ElmProt.STAT.ECU_DETECTED
        // the ECU only answered after a failed first attempt (e.g. ignition was off)
        val lateAnswer = new == ElmProt.STAT.CONNECTED &&
            (old == ElmProt.STAT.DISCONNECTED || old == ElmProt.STAT.CONNECTING)
        if (detected || lateAnswer) {
            elm.runAdapterProbe()
            elm.setService(ObdProt.OBD_SVC_DATA)
        }
    }
}
