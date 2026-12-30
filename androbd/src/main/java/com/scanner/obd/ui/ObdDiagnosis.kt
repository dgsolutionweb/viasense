package com.scanner.obd.ui

/** Where each monitor lives in AndrOBD's decoded PID 01 values, as bit masks. */
private data class Monitor(val name: String, val mnemonic: String, val supported: Int, val incomplete: Int)

private val monitorSources = listOf(
    Monitor("Catalisador", "status_catalyst_test", supported = 0x100, incomplete = 0x01),
    Monitor("Sensor O2", "status_oxygen_sensor_test", supported = 0x100, incomplete = 0x01),
    // misfire monitor; "status_ignition_monitoring" only says whether the engine is diesel
    Monitor("Ignição", "status_misfires", supported = 0x01, incomplete = 0x10),
    Monitor("Evaporativo", "status_evaporative_system_test", supported = 0x100, incomplete = 0x01),
)

const val MONITOR_UNSUPPORTED = "Não suportado"

/** Readiness monitors from the decoded PID 01 values, keyed by AndrOBD mnemonic. */
fun readinessFrom(values: Map<String, Any?>, fallback: List<ReadinessMonitor>): List<ReadinessMonitor> =
    fallback.map { monitor ->
        val source = monitorSources.firstOrNull { it.name == monitor.name }
        val bits = (values[source?.mnemonic] as? Number)?.toInt()
        when {
            source == null || bits == null -> monitor
            bits and source.supported == 0 -> monitor.copy(ok = false, statusLabel = MONITOR_UNSUPPORTED)
            bits and source.incomplete != 0 -> monitor.copy(ok = false, statusLabel = "Pendente")
            else -> monitor.copy(ok = true, statusLabel = "OK")
        }
    }

/** True only when "no codes" is something the ECU actually said. */
fun confirmedNoFaults(state: CockpitUiState): Boolean =
    state.sourceMode != DataSourceMode.GPS_MULTIMEDIA && state.dtcsRead && state.dtcCodes.isEmpty()

/** Only a temperature the car actually sent may be called normal. */
fun hasEngineReading(state: CockpitUiState): Boolean =
    state.usesCar && state.isConnected && state.coolantC > 0

/** Title of the scanner screen's summary card. */
fun scannerTitle(state: CockpitUiState): String = when {
    state.sourceMode == DataSourceMode.GPS_MULTIMEDIA -> "Modo Multimídia · Sem OBD2"
    state.dtcCodes.isNotEmpty() ->
        "${state.dtcCodes.size} ${if (state.dtcCodes.size == 1) "Código de Falha" else "Códigos de Falha"}"
    state.dtcsRead -> "Sistema OK · Sem Falhas"
    else -> "Códigos ainda não lidos"
}

fun scannerSubtitle(state: CockpitUiState): String = when {
    state.sourceMode == DataSourceMode.GPS_MULTIMEDIA -> "Conecte um ELM327 para diagnosticar"
    state.isScanningDtcs -> state.lastScanLabel
    state.dtcCodes.isNotEmpty() -> "${state.lastScanLabel} · ${drivingAdvice(state.dtcCodes.map { it.code })}"
    state.dtcsRead -> "${state.lastScanLabel} · Nenhum DTC confirmado na ECU"
    else -> "Toque em Ler Códigos para verificar"
}
